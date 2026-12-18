# FPV Drone

> **Alpha:** this mod is early and still changing. Expect bugs and balance changes, and back up your worlds.

A Fabric mod for Minecraft 26.3 that lets you fly an acro-mode FPV drone with a real RC controller, and race it through hoop courses you build yourself.

## Features

- **Real controller input:** fly with a USB RC transmitter, such as the DJI FPV Remote Controller 3, after a short calibration.
- **Acro flight:** physics with momentum, gravity and tilt, seen through a camera that leans with the drone.
- **Gear:** craft a drone, an FPV controller and FPV goggles. Place the drone in the world and fly it from where you stand.
- **Damage:** crashes wear the drone down, water and lava wreck it, and a destroyed drone drops as a Broken Drone you can repair.
- **Racing:** place hoops in three sizes, number them into a course with the Course Marker, and race timed laps. Endless laps are available, and new records are celebrated.
- **Sound:** four individually mixed motors, plus crash, hoop and record sounds.

## Requirements

- Minecraft **26.3**
- [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Java 25 or newer
- A USB RC controller in joystick mode (see [Controllers](#controllers))

Works alongside Sodium and Iris.

## Installing

1. Install Fabric Loader for Minecraft 26.3.
2. Put Fabric API and the `fpvdrone-*.jar` from [Releases](../../releases) in your `mods` folder.
3. Start the game. The items are in the creative inventory after the Spyglass, and their recipes unlock as you collect redstone and white wool.

## Flying

1. Plug in your controller and press **J** to calibrate it. This is needed once.
2. Wear the **FPV Goggles** in your helmet slot.
3. Right-click the ground with the **Drone** to place it.
4. Hold the **FPV Controller** and right-click the drone.
5. Pull the throttle all the way down to arm the motors, then fly.
6. Press **Shift** to stop flying. The drone drops where it is; punch it to pick it up.

You also stop flying when you take damage or fly out of signal range.

## Racing

1. Place **Small**, **Medium** and **Large Hoops**. Right-click a hoop to raise it, or sneak and right-click to lower it.
2. Right-click hoops with the **Course Marker**, in order, to number them. Hoop 1 is the Start/Finish.
3. Fly through the start to begin a lap, through every hoop in order, then back through the start to finish.

Press **N** to switch endless laps on or off. Best times are kept until you close the game.

## Controls

| Key | Action |
|---|---|
| J | Calibrate controller |
| N | Endless laps on/off |
| Shift | Stop flying |

You can rebind them under Options → Controls → FPV Drone.

## Controllers

Any controller that shows up as a USB joystick should work after calibration. It's tested with the DJI FPV Remote Controller 3.

Gamepads also work, but only get half the throttle range, because their sticks spring back to the middle.

## Known limitations

- Multiplayer and dedicated servers are untested.
- Only tested on Linux; Windows should work but is untested.
- Only one controller calibration is saved at a time.
- Best lap times are not saved between sessions.

## Building from source

```
./gradlew build
```

The jar is written to `build/libs/`.

## License

[MIT](LICENSE): free to use, modify and share.
