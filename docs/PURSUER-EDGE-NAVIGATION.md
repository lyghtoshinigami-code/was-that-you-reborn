# V10 edge recovery and descent integration

Recovery is attempted after repeated route failure, a stalled path, or failed ordinary patrol selection.
On the server, nearby unsupported directions are sampled without loading chunks; safe destinations are ranked away from those directions. A bounded native path takes the mob back onto supported ground. It walks rather than sprints during recovery, then resumes its prior behavior. Light, encounter bounds, collision, and existing sensory requirements remain authoritative.

## Descent extension point

`ListeningEntity.pendingDescent()` exposes an optional, short-lived `DescentCandidate(takeoff, landing, dropBlocks, sampledTick)`. The probe checks a loaded landing footprint, free body volume and a vertical corridor, and existing light and region constraints. It is advisory, **not a movement action**. The future descent skill should revalidate the candidate, reserve the locomotion controller, implement takeoff/fall/landing phases, and resume the previous route only after actual landing. No jump, gravity, fall-damage, or animation changes are included here.

Debug: set WTY_PURSUER_TRACE=1; look for [WTY PURSUER EDGE] and [WTY PURSUER DESCENT].
Test: flat platform, ledge with no landing, ledge with a landing, steps, light boundary, visual and acoustic pursuit.

## Ordinary descents

Before retreating from a stalled ledge, the V10 can choose a loaded, clear landing one to three blocks below. A dedicated short-lived walking controller takes it off the edge using normal movement, collisions and gravity; it stops on landing or timeout and resumes its AI. A larger descent remains an advisory candidate only. No changes to fall damage or animation assets.
