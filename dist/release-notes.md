## What's new since v0.1.113

### Engines and audio

- Orbit EV replaces Futuristic 2 with a new electric sound that responds to RPM and pedal input. Existing selections and per-engine settings carry over.
- Enable **Startup & shutdown sounds** under **Startup** for engine-specific starts and a short rundown on Stop or when Auto start drive stops playback in Park. This option is off by default.
- Combustion engines use one of two short CC0 starter recordings, then transition to live ignition, rev flare and idle. Futuristic and Orbit EV use synthesized power-up and power-down sounds.
- Starting while moving skips the sequence. Pressing the accelerator hands control back to the pedal. Returning to Drive during a Park rundown cancels the stop.
- Playback now pre-fills the audio buffer. The first start uses extra buffering and adjusts it as playback stabilizes or underruns occur. This targets cold-start stutter; performance during a busy MG4 boot still needs in-car confirmation.

### Instruments

- Added the **Futuristic** dashboard with a curved RPM ribbon, angled meters and an animated road that follows vehicle speed. With turbo disabled, the right meter shows the rev limit instead of boost.
- Switch between **km/h and mph** on all three dashboards. The app remembers the unit and layout independently of engine choice.
- Enable **Open instruments on launch** under **Startup** to go straight to your saved dashboard.
- Dashboard controls fade out after five seconds. Tap the display to bring them back. Back stays visible.
- Added stationary opening animations, smoother gauge movement and a redline warning. Moving off cancels the opening animation.
- Moved the Classic BOOST label below the needle for better readability.
