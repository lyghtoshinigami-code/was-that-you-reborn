# DARK TERROR — audiovisual feedback
- Purely visual, bounded camera tremor, first-person hand tremor and local third-person avatar sway. Never changes actual inputs, server rotation, position or movement. Full visual mode only; terrorTremor=false disables it.
- The existing vignette and fog remain. No numerical countdown.
- Vanilla world categories begin falling immediately at the first exposure tick and reach 1% at the threshold (including MUSIC, not the master volume), including existing sounds; master and voice category are exempt. Restore naturally after returning to light. No change to saved sliders.
- Three variable local vanilla sound cues per exposure (7.5–13.5s, 19–27s, 32.5–41.5s), heartbeat from 8s with intervals decreasing from 30 to 9 client ticks, plus a low pitched vanilla beacon hum from 10s that intensifies until the threshold. After 45s the random cues cease but the tension loop and heartbeat remain. Both stop when light returns or the final impact occurs. At the threshold, the local impact and translated chat message identify DARK TERROR. Sounds are stock placeholder effects at bounded gain, not actual entity presence or custom acoustic physics.
- terrorSounds=false in config/wty-darkness-client.properties disables cues and world attenuation. Old configs use true by default. Restart client after editing.
- No SVC or voice source files touched. The avatar remains under player control. The server still uses the existing 1200 tick consequence.
- Three pure rule tests cover timing and monotonic curves. Full compilation and runtime compatibility (especially sound engine and render mixins) require validation. Check recovering light, disconnect/reconnect, playing music before entering darkness, sliders, reduced/off mode, first/third person, two separate clients and voice communications.

Message: A escuridão te consumiu. No mechanic label.
