package wasthatyou.darkness.events;

/** Project a world-space route into local WASD axes, preserving the camera yaw. */
final class PresenceMovementInput {
    record Axes(float strafe,float forward){}
    static Axes project(double dx,double dz,float yaw){
        double length=Math.hypot(dx,dz);
        if(length<1e-5)return new Axes(0,0);
        double radians=Math.toRadians(yaw),sin=Math.sin(radians),cos=Math.cos(radians);
        double x=dx/length,z=dz/length;
        return new Axes((float)(x*cos+z*sin),(float)(-x*sin+z*cos));
    }
    static String keys(Axes a){
        String forward=a.forward()>.25?"W":a.forward()<-.25?"S":"";
        String side=a.strafe()>.25?"A":a.strafe()<-.25?"D":"";
        return forward+side;
    }
}
