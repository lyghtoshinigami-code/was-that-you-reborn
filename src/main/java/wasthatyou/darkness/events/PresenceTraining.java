package wasthatyou.darkness.events;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;

/** Optional local interpreter. No command execution, world access or raw chat retention. */
final class PresenceTraining {
    enum Intent { COME, FOLLOW, WOOD, MINE, EAT, CRAFT, BUILD, DEPOSIT, SMELT, DEFEND, SPAR, OBSERVE, WAIT, FREE, OPEN, CLOSE, PICKUP, PLACE, PRAISE, RETRY, UNKNOWN }
    static CompletableFuture<Intent> interpret(String input){
        if(input.length()>240)return CompletableFuture.completedFuture(Intent.UNKNOWN);
        var json=new JsonObject();
        json.addProperty("prompt","Classifique a instrução em português em UMA palavra da lista: COME (vem cá), FOLLOW (segue), WOOD (pega madeira), MINE (minere pedra ou minério), EAT (coma), CRAFT (fabrique), BUILD (construa), DEPOSIT (guarde no baú), SMELT (use a fornalha), DEFEND (enfrente um mob hostil), SPAR (treino de combate com o instrutor), OBSERVE (observe), WAIT (espere), FREE (livre/pare), OPEN (abra porta), CLOSE (feche porta), PICKUP (recolha), PLACE (coloque um bloco), PRAISE (elogio), RETRY (tente novamente), UNKNOWN. Não execute nada. Texto: "+input);
        var options=new JsonObject();options.addProperty("temperature",0);options.addProperty("num_predict",24);json.add("options",options);
        return PresenceOllama.generate(()->json,15).thenApply(response->{
            String value=response.trim().toUpperCase(java.util.Locale.ROOT);
            try{return Intent.valueOf(value);}catch(IllegalArgumentException ex){return Intent.UNKNOWN;}
        }).exceptionally(ex->Intent.UNKNOWN);
    }
    static Intent direct(String input){
        String s=java.text.Normalizer.normalize(input.toLowerCase(java.util.Locale.ROOT),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").trim();
        return switch(s){
            case "vem ca","venha","come" -> Intent.COME;
            case "me segue","siga me","follow" -> Intent.FOLLOW;
            case "pega madeira","corta madeira","wood" -> Intent.WOOD;
            case "minera","minere","minera pedra","pega minerio","mine" -> Intent.MINE;
            case "come comida","coma","eat" -> Intent.EAT;
            case "crafta","fabrique","craft" -> Intent.CRAFT;
            case "constroi","construa","build" -> Intent.BUILD;
            case "guarda no bau","deposite","deposit" -> Intent.DEPOSIT;
            case "usa fornalha","funda","smelt" -> Intent.SMELT;
            case "se defende","defenda","defend" -> Intent.DEFEND;
            case "treina combate","spar" -> Intent.SPAR;
            case "olha","observe","observe me" -> Intent.OBSERVE;
            case "espera","wait" -> Intent.WAIT;
            case "livre","pare","free" -> Intent.FREE;
            case "abre a porta","abre porta","open" -> Intent.OPEN;
            case "fecha a porta","fecha porta","close" -> Intent.CLOSE;
            case "pega item","recolha","pickup" -> Intent.PICKUP;
            case "coloca bloco","place" -> Intent.PLACE;
            case "muito bem","praise" -> Intent.PRAISE;
            case "tenta novamente","retry" -> Intent.RETRY;
            default -> Intent.UNKNOWN;
        };
    }
}
