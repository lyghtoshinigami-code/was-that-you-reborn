# The Dread Refinement

Goal: preserve ordinary survival and make an uncertain encounter meaningful without adding another creature or turning every cue into a pursuit.

- The director remembers emitted event, cue, and subtype identifiers, bounded to 160 marks over 120 active minutes. Repetition reduces weight rather than permanently disabling content. Ordinary events have longer minimum spacing.
- Existing traces may seed a local environmental thread. A thread can produce up to two related hints, with at least twelve active minutes between follow-ups. Threads expire after an hour and only use already-loaded, eligible terrain; no extra entity or timed chase is created by a thread.
- Other's ordinary peripheral appearances can stand still or follow a brief, plausible path; they do not track the player in these variants. Direct observation still ends an apparition.
- Opportunistic large-monster manifestations are rare: surface total-darkness exposure needs 20–50 uninterrupted seconds, starting from day two. Optional director physical events start from day three. Physical appearances enforce a shared 25–50 active-minute cooldown; ordinary patrols can end after 45–120 seconds while active pursuit is not cut short by this timer. Required cave exposure behavior and special encounters retain their separate mechanics.
- Client config `psychologicalMode=true` defaults to sparse, spatial environmental audio, less vignette, no routine score/heartbeat/mirrored footsteps, and no routine visual warning effects. Set it to `false` to restore the legacy client presentation. Explicit encounter audio remains.
- The default darkness visit can contain no added ambient cue (45%), or one or two subdued cues (55%). These are not a creature countdown.

Validation: deterministic tests cover the pure selection, bounded memory, cooldowns, thread timing, and sparse sound plan. Gameplay should be checked in long ordinary survival sessions as well as explicit special encounters; the probabilities are initial tuning, not a guarantee about player experience.
