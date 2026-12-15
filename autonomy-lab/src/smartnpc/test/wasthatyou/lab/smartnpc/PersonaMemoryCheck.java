package wasthatyou.lab.smartnpc;
public final class PersonaMemoryCheck {
    public static void main(String[] args) {
        PersonaMemory m = new PersonaMemory();
        if (m.preference() != null) throw new AssertionError("empty memory");
        m.observe(PersonaMemory.Activity.MINING);
        if (m.preference() != null) throw new AssertionError("one observation");
        m.observe(PersonaMemory.Activity.MINING);
        if (m.preference() != PersonaMemory.Activity.MINING) throw new AssertionError("learn mining");
        for (int i=0;i<100;i++) m.observe(PersonaMemory.Activity.BUILDING);
        if (m.score(PersonaMemory.Activity.BUILDING)!=64 || m.preference()!=PersonaMemory.Activity.BUILDING)
            throw new AssertionError("bounded adaptive learning");
        m.sight();
        PersonaMemory n = new PersonaMemory();
        n.restore(m.sightings(),m.observations(),m.snapshot());
        if(n.preference()!=m.preference() || n.sightings()!=1 || n.observations()!=102)
            throw new AssertionError("round trip");
        n.restore(-1,-1,new int[]{-3,200});
        if(n.sightings()!=0 || n.score(PersonaMemory.Activity.MINING)!=0 || n.score(PersonaMemory.Activity.BUILDING)!=64)
            throw new AssertionError("restore clamp");
        System.out.println("WTY persona memory: checks passed");
    }
}
