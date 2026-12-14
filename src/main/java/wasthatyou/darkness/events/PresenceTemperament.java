package wasthatyou.darkness.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** Simulated affect: bounded, decaying state that changes decisions, not consciousness. */
final class PresenceTemperament {
    private double curiosity=.55,confidence=.45,frustration=.1,fear=.1,contentment=.4;
    private final PresenceAnger anger=new PresenceAnger();
    PresenceAnger anger(){return anger;}
    void provoked(java.util.UUID who,int age){anger.damaged(who,age);frustration=limit(frustration+.12);}
    void obstructed(java.util.UUID who,int age){anger.blocked(who,age);frustration=limit(frustration+.08);}
    private float lastHealth=20;
    private int nextSample,nextGesture,gestureUntil,gestureStart,repeatCount,lastContact;
    private boolean previousCrouch,previousSwing,gestureBegan;
    private java.util.UUID repeatedMob;
    private String gesture="none";
    private Vec3 gestureTarget;
    private static double limit(double n){return Math.max(0,Math.min(1,n));}
    void result(boolean success){
        if(success){confidence=limit(confidence+.08);contentment=limit(contentment+.09);frustration=limit(frustration-.09);}
        else{frustration=limit(frustration+.13);confidence=limit(confidence-.05);}
    }
    double weight(PresencePlayerBrain.Goal goal){
        return switch(goal){
            case EXPLORE,OBSERVE_MOB -> .6+curiosity*.9-fear*.35;
            case WOOD,MINE,CRAFT,STATION,SMELT,FURNACE -> .75+confidence*.45+contentment*.25;
            case REST -> .65+fear+frustration*.65;
            case HUNT -> Math.max(.15,.65+confidence*.4+frustration*.3-fear);
            default -> 1;
        };
    }
    void tick(OtherPresenceEntity body,ServerLevel level,ServerPlayer player,int age,boolean dark){
        if(body.getHealth()<lastHealth){fear=limit(fear+.32);frustration=limit(frustration+.13);}
        lastHealth=body.getHealth();
        if(age>=nextSample){
            nextSample=age+20;
            fear=limit(fear+(dark?.045:-.025)+(body.getHealth()<8?.03:0));
            frustration=limit(frustration-.012);
            contentment=limit(contentment+(body.getHealth()>16?.008:-.018));
            curiosity=limit(curiosity+.005-(dark?.025:0));
            LivingEntity close=null;
            for(var mob:level.getEntitiesOfClass(LivingEntity.class,body.getBoundingBox().inflate(3))){
                if(mob==body||mob instanceof ServerPlayer||mob instanceof OtherPresenceEntity||mob instanceof Enemy||!body.perceives(mob))continue;
                close=mob;break;
            }
            if(close!=null){
                if(close.getUUID().equals(repeatedMob)&&age-lastContact<=40)repeatCount++;else{repeatedMob=close.getUUID();repeatCount=1;}
                lastContact=age;
                if(repeatCount>3)frustration=limit(frustration+.025);
            }else if(age-lastContact>80){repeatedMob=null;repeatCount=0;}
        }
        if(player==null||!player.isAlive()||body.distanceToSqr(player)>64||!body.perceives(player)){
            previousCrouch=false;previousSwing=false;return;
        }
        boolean facing=player.getLookAngle().dot(body.getEyePosition().subtract(player.getEyePosition()).normalize())>.65;
        boolean crouch=player.isShiftKeyDown(),swing=player.swinging;
        boolean greet=facing&&crouch&&!previousCrouch;
        boolean wave=facing&&swing&&!previousSwing&&player.getMainHandItem().isEmpty()&&body.distanceToSqr(player)>9;
        previousCrouch=crouch;previousSwing=swing;
        if((greet||wave)&&age>=nextGesture&&fear<.75){
            gesture=greet?"crouch_reply":"wave_reply";gestureStart=age;gestureUntil=age+60;nextGesture=age+100;gestureBegan=false;
            gestureTarget=player.getEyePosition();
            PresenceMemory.get(level).learnActivity(level,player.getUUID(),body.blockPosition(),"gesture_"+gesture);
        }
    }
    boolean wantsGesture(int age){return age<gestureUntil&&gestureTarget!=null;}
    boolean gesture(OtherPresenceEntity body,int age,boolean available){
        if(age>=gestureUntil){gesture="none";return false;}
        if(!available)return false;
        if(gestureTarget==null)return false;
        if(!gestureBegan){gestureBegan=true;gestureStart=age;gestureUntil=age+20;}
        int elapsed=age-gestureStart;
        body.getNavigation().stop();
        if(gesture.equals("crouch_reply")){
            body.lookAtPoint(gestureTarget.add(0,elapsed%10<5?-.35:.15,0));
            body.setShiftKeyDown(elapsed%10<5);
        }else{
            body.lookAtPoint(gestureTarget);
            if(elapsed==0||elapsed==8)body.swing(InteractionHand.MAIN_HAND);
        }
        return true;
    }
    boolean crouching(int age){return gestureBegan&&gesture.equals("crouch_reply")&&age<gestureUntil&&(age-gestureStart)%10<5;}
    boolean gesturing(int age){return gestureBegan&&!gesture.equals("none")&&age<gestureUntil;}
    String disposition(){
        if(fear>.55)return "cautious";
        if(frustration>.55)return "frustrated";
        return confidence>curiosity?"confident":"curious";
    }
    String status(){return String.format(java.util.Locale.ROOT,"curiosity=%.2f confidence=%.2f frustration=%.2f fear=%.2f contentment=%.2f gesture=%s",curiosity,confidence,frustration,fear,contentment,gesture);}
}
