# SKM4 Core

The main SKM4 mod, for the server and every client: courier letters, Hahamove parcels, Gerak rides, money and pay, legendary weapons, the admin panel, credits and key layout.

This source builds the same files as the jar in `mods/` from pack 1.8.0.

## Folders

| | |
|---|---|
| `src/main` | code and assets |
| `src/devtest` | test-only commands, left out of the pack jar |
| `tools` | scripts that generate textures, sounds, credits and key layouts |

## Build

1. Install Java 21.
2. Put the mods below in `libs/`. They are only compiled against and belong to other authors, so they are not stored here.
3. Run `./gradlew build -Ppackjar` in this folder. Always use `-Ppackjar` for the pack, or the test commands are included.

The jar is `build/libs/skm4core-1.21.1-1.0.0.jar`.

## Mods needed in `libs/` (SHA-256)

```
203f673ec7ea9e805ef10aff2725d770e0d9fba7add801dec5e31b312b419c01  backpacked-neoforge-1.21.1-3.0.5.jar
84188457b9ef22e74113f1856fca7ffeb1195445627bfdf976f2e3006f0f3f5b  curios-neoforge-9.6.1+1.21.1.jar
4f700ca20bbdac4d715ad0070addec1e2b6b1da386f59eabd8f101ca414697b1  fancymenu-3.11.2.jar
204be9ccb8632a56a87aee9aab4c7874d0f6749f566c07f5dd420d24e24dc8b0  gravestone-neoforge-1.21.1-1.0.40.jar
fd252bc5466bb94e38d2386bafb9926b798bc250b26e1a3aa80f878ebccbc4a5  grieflogger-1.2.10-1.21.1-neoforge.jar
9b28f3aab377fe1ff479255b4e3da7a7b8707aca1a6ce2343a4bb1ba79af4140  inventorybackups-neoforge-1.21.1-3.2.0.jar
eab499cef7a837020e16ce61493ff07d15fd5b43e54e18a77bfa6c4ffcea05f4  lightmanscurrency-1.21-2.3.0.6.jar
```
