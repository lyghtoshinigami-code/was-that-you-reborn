package wasthatyou.voice;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.net.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Separate opt-in RAM-only cache of complete fixed-list utterances.
 * No transcript or PCM is supplied to the fragment index from this cache. */
final class RamSpeechArchive {
    static final int SLOTS=6, MAX_BYTES=192000;
    private static final String[] LABELS={"retorno","saudação","descoberta","dúvida","reação","despedida"};
    private static final String KEY=System.getenv("WTY_RAM_KEY");
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static final Object LOCK=new Object();
    private static volatile long revision;
    private static volatile long retryAfter;
    private static volatile String lastResult="sem tentativa";
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"WTY-whole-ram");t.setDaemon(true);return t;
    });
    static long revision(){return revision;}
    static String label(int slot){return LABELS[slot];}
    static int category(String text){
        String normalized=LanguageLexicon.normalize(text).replaceAll("[.!?]+$","").strip().replaceAll("\\s+"," ");
        return switch(normalized){
            case "eu voltei","já voltei","acabei de chegar" -> 0;
            case "bom dia","boa tarde","e aí" -> 1;
            case "achei alguma coisa","olha isso","que legal" -> 2;
            case "não entendi","que estranho","não sei" -> 3;
            case "faz sentido","tá bom","ah entendi" -> 4;
            case "até mais","já volto","boa noite" -> 5;
            default -> -1;
        };
    }
    private static boolean configured(){return KEY!=null&&KEY.matches("[a-fA-F0-9]{32,64}");}
    private static String scope(ServerPlayer p){
        try{
            String identity=p.getServer().getWorldPath(LevelResource.ROOT).toRealPath().toString()+"|"+p.getUUID();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
        }catch(Exception e){return null;}
    }
    private record Response(int status,byte[] body){}
    private static Response request(String scope,int slot,String method,byte[] body) throws IOException {
        if(!configured()||scope==null)throw new IOException("cache unavailable");
        var uri=URI.create("http://127.0.0.1:37651/v1/"+scope+(slot<0?"":"/"+slot));
        var c=(HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
        try{
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(200);c.setReadTimeout(350);
            c.setRequestMethod(method);c.setRequestProperty("Authorization","Bearer "+KEY);
            c.setRequestProperty("Connection","close");
            if(body!=null){
                c.setDoOutput(true);c.setFixedLengthStreamingMode(body.length);
                try(var out=c.getOutputStream()){out.write(body);}
            }
            int status=c.getResponseCode();
            if(status!=200)return new Response(status,new byte[0]);
            try(var in=c.getInputStream()){
                byte[] bytes=in.readNBytes(MAX_BYTES+1);
                if(bytes.length>MAX_BYTES)throw new IOException("response too large");
                return new Response(status,bytes);
            }
        }finally{c.disconnect();}
    }
    static void observe(ServerPlayer p,String text,short[] whole){
        int slot=category(text);
        if(slot<0||!configured()||!VoiceConsent.ramArchiveAllowed(p)||whole==null
                ||whole.length<3200||whole.length>96000||!BUSY.compareAndSet(false,true))return;
        var meter=PlaybackLevel.measure(whole);
        if(meter.rms()<100||meter.clipped()*100L>whole.length){BUSY.set(false);return;}
        String scope=scope(p);long current=revision;
        if(scope==null){BUSY.set(false);return;}
        try{
            WORKER.execute(()->{
                try{
                    synchronized(LOCK){
                        if(current!=revision||System.nanoTime()<retryAfter)return;
                        byte[] bytes=new byte[whole.length*2];
                        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(whole);
                        try{
                            var result=request(scope,slot,"PUT",bytes);
                            lastResult=switch(result.status()){
                                case 201 -> "gravação integral salva";
                                case 204 -> "categoria já preenchida";
                                case 403 -> "chave inválida";
                                case 409 -> "limite de mundos atingido";
                                default -> "HTTP "+result.status();
                            };
                            if(result.status()==201)System.out.println("[WTY RAM] WHOLE_SAVED | category="+label(slot));
                            else if(result.status()!=204)retryAfter=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
                        }finally{java.util.Arrays.fill(bytes,(byte)0);}
                    }
                }catch(IOException e){synchronized(LOCK){lastResult="processo indisponível";retryAfter=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);}}
                finally{BUSY.set(false);}
            });
        }catch(RejectedExecutionException e){BUSY.set(false);}
    }
    static short[] read(ServerPlayer p,int slot){
        if(slot<0||slot>=SLOTS||!VoiceConsent.ramArchiveAllowed(p))return null;
        try{
            var result=request(scope(p),slot,"GET",null);byte[] bytes=result.body();
            if(result.status()!=200||bytes.length<6400||bytes.length>MAX_BYTES||bytes.length%2!=0)return null;
            short[] pcm=new short[bytes.length/2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            return pcm;
        }catch(IOException e){return null;}
    }
    static boolean clear(ServerPlayer p){
        synchronized(LOCK){
            revision++;retryAfter=0;
            try{return request(scope(p),-1,"DELETE",null).status()==204;}
            catch(IOException e){return false;}
        }
    }
    static int clearCommand(ServerPlayer p){
        if(!VoiceConsent.privateOwner(p))return 0;
        VoicePlayback.stopScope(p.getUUID(),VoicePlayback.Scope.RAM_ARCHIVE);
        boolean ok=clear(p);
        tell(p,ok?"Cache RAM limpo.":"Exclusão não confirmada: encerre o processo auxiliar.");
        return ok?1:0;
    }
    static void diagnostics(ServerPlayer p){
        if(!VoiceConsent.ramArchiveAllowed(p)){tell(p,"Cache RAM OFF");return;}
        tell(p,"Cache RAM ON | chave="+(configured()?"configurada":"ausente/inválida")
            +" | tarefa="+(BUSY.get()?"ocupada":"livre")+" | último resultado="+lastResult
            +" | recuperação="+Math.max(0,TimeUnit.NANOSECONDS.toSeconds(retryAfter-System.nanoTime()))+"s");
    }
    static int status(ServerPlayer p){
        if(!VoiceConsent.ramArchiveAllowed(p)){tell(p,"Cache desativado. /wty consent archive ram on");return 0;}
        try{
            var r=request(scope(p),-1,"GET",null);
            if(r.status()!=200||r.body().length!=SLOTS)throw new IOException("invalid status");
            var out=new java.util.StringJoiner(" | ");
            for(int i=0;i<SLOTS;i++)out.add((i+1)+" "+label(i)+": "+(r.body()[i]=='1'?"salva":"vazia"));
            tell(p,out.toString());return 1;
        }catch(IOException e){tell(p,"Processo RAM indisponível. Confira a janela auxiliar e a chave da sessão.");return 0;}
    }
    private static void tell(ServerPlayer p,String text){p.sendSystemMessage(Component.literal("[WTY RAM] "+text));}
}
