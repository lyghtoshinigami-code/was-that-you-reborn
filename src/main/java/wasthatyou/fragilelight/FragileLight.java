package wasthatyou.fragilelight;

public final class FragileLight {
    private FragileLight(){}
    public static void initialize(){
        FragileBlocks.register();
        CoalMoisture.initialize();
        TorchWeather.initialize();
        RebornAdvancements.initialize();
    }
}
