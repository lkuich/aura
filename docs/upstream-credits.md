# Upstream AARE credits

These acknowledgements come from the [AARE 1.6.0 README](https://github.com/prototux/AARE/blob/5d726fcdb4df43ba06dc56e52979a0082579a7f0/README.md#thanks).

To [@dustfeather](https://github.com/dustfeather), for a security review of AARE and the fixes
that came with it:

- the protocol: the handshake order enforced, fragment reassembly capped;
- trust: new or changed head unit certificates need your approval, the developer head unit
  server is reachable through adb only unless you open it to the network;
- car apps: the microphone, location and calls need the app's own permission or your action,
  artwork and notification images only load from the app that supplied them;
- wireless: open Wi-Fi refused, and the local network permission Android 17 needs;
- the phone screen off by default and paused while the phone is locked;
- GitHub Actions pinned to commits, and Dependabot;

and for the first test of AARE in a real car.

Code fixes and docs from [@s-ratashnyuk](https://github.com/s-ratashnyuk) (zero-panel touch
mapping, the map pinch gesture, standalone apps during screen sleep),
[@JVKeller](https://github.com/JVKeller) (Mazda command-knob focus, the black screen after
connecting), [@jameswynn](https://github.com/jameswynn) (a copyable connection log, and the Ford
Mustang Mach-E fixes: zero-omitting head units, two media and guidance channels, touch in visible
pixels, the wireless Bluetooth wait), [@pafolol](https://github.com/pafolol) (the Samsung USB
permission fix), [@jooray](https://github.com/jooray) and [@KrishnaX12](https://github.com/KrishnaX12)
(README and key-extraction docs), [@freezed23](https://github.com/freezed23) (the Samsung
separate-app-sound write-up), [@MattMaaaan](https://github.com/MattMaaaan) (diagnosing and patching
navigation location while the phone is locked, the reverse-camera video restart, car audio through
Shizuku, the Ford SYNC 2.5 audio crackle and the home screen's map card),
[@l0rdg3x](https://github.com/l0rdg3x) (head units on Google's receiver library, audio focus,
pausing and resuming the music with the car, the home screen's music card, "Map always big", the
desktop head unit's test options, and vehicles.json errors that say where without quoting it),
[@akanshu-sapra](https://github.com/akanshu-sapra) (the black screen on Android 8),
[@filipeniquini](https://github.com/filipeniquini) (navigation messages for protocol 1.5 head units,
calls through the car on the VW Play), [@jhahvhi](https://github.com/jhahvhi) (the bar that
vanished behind a full-screen map, the margin under the map card),
[@PCCV](https://github.com/PCCV) (one frame per USB transfer, for head units that reset the link
otherwise), [@Charlie284](https://github.com/Charlie284) (the Xposed module that actually loads)
and [@HyperCriSiS](https://github.com/HyperCriSiS), whose fork's fixes were ported into 1.5.0 (the
certificate kept and the Trust button that stays after a dropped link, car apps' permission
prompts, navigation apps out of the messaging list, the map card clear of its buttons, and white
app icons that stay visible on light themes) and whose fork's features were ported into 1.6.0
(settings backup, the car rail's own apps and compact size, the calendar agenda, split screen,
video from media apps, the assistant on the car screen and its car links), along with his own
Shizuku audio priority, car keys in the connection log, Recents after a phone app, a fresh USB
link replacing a stale retry, and the screen-capture consent kept.

Head-unit reports from [@Shane11r](https://github.com/Shane11r),
[@dani203](https://github.com/dani203), [@pgwipeout](https://github.com/pgwipeout),
[@tylertneal](https://github.com/tylertneal), [@rutgerputter](https://github.com/rutgerputter),
[@ranjowd](https://github.com/ranjowd), [@remyzerems](https://github.com/remyzerems),
[@breversa](https://github.com/breversa), [@alkralor](https://github.com/alkralor),
[@xaoc7](https://github.com/xaoc7), [@matthias-hoste](https://github.com/matthias-hoste),
[@paulhiggs](https://github.com/paulhiggs), [@F4FXL](https://github.com/F4FXL),
[@sheshuv](https://github.com/sheshuv), [@NorwegianGoat](https://github.com/NorwegianGoat),
[@rogerngks](https://github.com/rogerngks), [@notsobadd](https://github.com/notsobadd),
[@Rikardogonc](https://github.com/Rikardogonc), [@opalek84](https://github.com/opalek84),
[@l0rdg3x](https://github.com/l0rdg3x),
[@spasticmonkey55-glitch](https://github.com/spasticmonkey55-glitch),
[@gitzone83](https://github.com/gitzone83), [@djshag01](https://github.com/djshag01),
[@mirchisait](https://github.com/mirchisait), [@filipeniquini](https://github.com/filipeniquini),
[@MattMaaaan](https://github.com/MattMaaaan), [@cfercl](https://github.com/cfercl),
[@6600024d](https://github.com/6600024d), [@rtdtwo](https://github.com/rtdtwo),
[@AlexDalas](https://github.com/AlexDalas), [@Murilesco](https://github.com/Murilesco),
[@PCCV](https://github.com/PCCV), [@cadecomposer](https://github.com/cadecomposer),
[@Gh61](https://github.com/Gh61), [@PuffinDro](https://github.com/PuffinDro),
[@Mcheimech](https://github.com/Mcheimech), [@Pouch11](https://github.com/Pouch11),
[@taage](https://github.com/taage), [@cinaeco](https://github.com/cinaeco),
[@carelinus](https://github.com/carelinus), [@jackburton79](https://github.com/jackburton79),
[@Captainyamez](https://github.com/Captainyamez), [@ThomasHawaii](https://github.com/ThomasHawaii)
and [@Lenrock67](https://github.com/Lenrock67)
— see [Tested on real head units](https://github.com/prototux/AARE/blob/5d726fcdb4df43ba06dc56e52979a0082579a7f0/README.md#tested-on-real-head-units) for the cars. Reports and ideas that
led to changes from [@sadorowo](https://github.com/sadorowo) (a car that stops acknowledging audio,
#82), [@henkv1](https://github.com/henkv1) (connections from the phone itself, #131),
[@kveld9](https://github.com/kveld9) (the translations, #51), [@Ronsone](https://github.com/Ronsone)
(the Audi A3's authentication answer, #43), [@pollio2008](https://github.com/pollio2008) (more
navigation apps on the phone screen, discussion #150), [@Delgrey](https://github.com/Delgrey)
(Open Headunit, discussion #47), [@Pirrotto](https://github.com/Pirrotto) (navigation with the phone
locked, #329), [@JVKeller](https://github.com/JVKeller) (the knob/D-pad check, #320) and
[@burtshulman](https://github.com/burtshulman) (Android 6 and 7, discussion #314). And tips from
[@teccheck](https://github.com/teccheck) (the `adb root` audio grant) and
[@JVKeller](https://github.com/JVKeller) (the screen-capture appops grant).
