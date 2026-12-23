# Fate/Grand Automata: Personal Order

**FGA: Personal Order** (FGA-PO) is a personal fork of [Fate/Grand Automata](https://github.com/Fate-Grand-Automata/FGA). It retains the upstream MIT license and credits. It is not an official FGO application.

Release application ID: `io.github.typekmt.fga.po`. No initial signed release is implied by the source code or a successful build. The maintainer signs and distributes only after separate approval. [Maintenance and coexistence guide](docs/MAINTENANCE.md).

[Upstream project CI](https://github.com/Fate-Grand-Automata/FGA/actions/workflows/ci.yml) (not Personal Order validation evidence).

[![Discord Banner 2](https://discordapp.com/api/guilds/1117873862500163684/widget.png?style=banner2)](https://tinyurl.com/2z2d6wuz)

Auto-battle app for FGO (Android 7 or later, no need for root on phones).

See the [upstream website](https://fate-grand-automata.github.io) for the original FGA. Personal Order distribution is separate; no APK is published automatically.

This is a **Kotlin** port of [FGO-Lua][FGOLua] as an Android app with UI for configuration and without a time-limit on use.  
The standard path works from screen images and Accessibility gestures; Personal Order adds no game-process, traffic-interception or detection-bypass capabilities. Automation can still violate service rules or incur account sanctions; no guarantee is made.
It's not made to do the story for you, but to automate the mundane farming.

Having Trouble? See the [Troubleshooting Guide](https://github.com/Fate-Grand-Automata/FGA/wiki/Troubleshooting) first.

## Video Guide by @reconman

[![Watch the video guide](https://img.youtube.com/vi/JOwupZ4W8AQ/sddefault.jpg)](https://youtu.be/JOwupZ4W8AQ)

## How to Use?

1. Install only a separately approved Personal Order build with the expected application ID and signing certificate. Use a separate data folder when prompted.
2. Click on `Start Service` and give all the permissions it asks for.
3. Open FGO. Now, you can see a button with play icon on it floating on screen.
4. Go to the node you want to farm.
5. Press Play to start. The same button can be pressed to pause/stop later.

Check the [Troubleshooting Guide](https://github.com/Fate-Grand-Automata/FGA/wiki/Troubleshooting) first if you face any problems.

## How to make/use images of Servant/CE/Friend?

See the wiki page for [Support Image Maker](https://github.com/Fate-Grand-Automata/FGA/wiki/Support-Image-Maker).

## What about other scripts like Lottery and Friend Gacha?

When you click on the PLAY button, the app detects which script can be run on the current screen and presents it to you.

## How does it work?

This is a native Android app written in Kotlin.
We use [OpenCV](https://opencv.org/) for image recognition,
[Media Projection](https://developer.android.com/reference/android/media/projection/MediaProjection) for taking screenshots
and [Accessibility Service](https://developer.android.com/guide/topics/ui/accessibility) for clicking/swiping.

## Contributing

If you want to contribute, read the [Contribution Guide](CONTRIBUTING.md).

## Acknowledgements

- [FGO-Lua][FGOLua] developers are the real deal. Without them this app won't exist.
- The icons are from https://materialdesignicons.com/

[FGOLua]: https://github.com/29988122/Fate-Grand-Order_Lua

## Like the project? Want to support us?

<a href='https://ko-fi.com/W7W0F7D9T' target='_blank'><img height='36' style='border:0px;height:36px;' src='https://storage.ko-fi.com/cdn/kofi2.png?v=3' border='0' alt='Buy Me a Coffee at ko-fi.com' /></a>

Code/doc contributions are surely welcome!

The upstream project maintains its own POEditor translations. Personal Order changes are kept in local resource files; do not upload them to the upstream service.
