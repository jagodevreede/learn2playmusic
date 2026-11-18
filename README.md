# Learn2PlayMusic - Saxophone Learning App

## Overview
A JavaFX desktop application that helps learn baritone saxophone using MusicXML sheet music. Features include:

- **MusicXML Support**: Loads .mxl and .xml files with sheet music rendering
- **Real-time Pitch Detection**: Uses microphone input with TarsosDSP for saxophone detection
- **Metronome**: Built-in metronome with adjustable tempo for timing practice
- **Sound Variants**: CLICK, KICK, RIMSHOT, WOODBLOCK, COWBELL sounds
- **Scoring System**: 1000-point maximum score with dynamic normalization, streak bonuses
- **Performance Analysis**: Measures timing (±30ms) and pitch (±50 cents) accuracy
- **Gamification**: Score/streak tracking for motivation

## Setup
- Java 25+ (Zulu 25.0.3) and Maven 3.10+
- Run `mvn -q compile -pl desktop` to build
- Launch with `mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main`

## Usage
1. Load a MusicXML file using the "Load File" button
2. Adjust tempo using the dropdown menu
3. Click "Start Mic" to enable saxophone detection (requires microphone permission)
4. Click "Start Metronome" to play along with timing
5. Use "Play Through" to step through notes in sync with the metronome
6. Score updates in real-time with score/streak display

## Architecture
- **core module**: Pure Java library for parsing and scoring
- **desktop module**: JavaFX UI with sheet music rendering and audio input
- **TarsosDSP**: Used for low-latency microphone capture and pitch detection

## Screenshot Verification
Run with `-Ddemo.screenshot=true` to capture a screenshot for verification:
```
mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main -Dexec.args="<file>" -Ddemo.screenshot=true
```

## Current Status
✅ MusicXML loading and rendering
✅ Microphone input with pitch detection  
✅ Metronome with multiple sound variants  
✅ Real-time scoring and streaks  
✅ Intuitive UI with all required controls  
✅ Viewport sizing fixed (no more right-edge clipping)  

## Next Steps
- Add automatic tempo detection from first 2 bars (planned)
- Package as distributable JAR
- Implement drum detection support (future)