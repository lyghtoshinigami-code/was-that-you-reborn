package wasthatyou.awakening.fabric;

import wasthatyou.awakening.ObserverRuntime;

/** Implemented by the server itself. No global registry of saves or references to worlds. */
public interface MindHost {
    ObserverRuntime wtyMindObserver();
    void wtyMindObserver(ObserverRuntime observer);
}
