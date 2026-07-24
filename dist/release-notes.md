MG4Zorst v0.1.67

Gearbox + version fix.

- Gearbox: fixed the "wavy" rev trace under steady acceleration. Every gear used to sweep the whole idle-to-peak range, so under constant acceleration every upshift landed at the same rpm and the revs made an identical saw-tooth over and over. Higher gears now land progressively higher after each upshift (a shorter rev drop as the box climbs), like a real gearbox whose ratios close up in the higher gears, so the swing shrinks up the box instead of repeating.
- All existing per-gear shift-speed and Eco/Normal/Sports tuning is unchanged; only the in-gear rev band was reshaped.
- Version reporting fixed: this APK correctly reports 0.1.67. The previous v0.1.66 release accidentally shipped a 0.1.62 build because the v0.1.66 tag was placed on an old commit; this release is tagged on the current code.
- Turbo and per-engine synth tone work is still in progress and comes next.
