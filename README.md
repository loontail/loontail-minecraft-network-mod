# Loontail Minecraft Network (Fabric mod)

Client-side Fabric mod for Minecraft **1.21.4** that connects to the
[Loontail Minecraft Network Service](../loontail-minecraft-network-service):
friends, presence/statuses, and joining your friends' local worlds through the
service's relay tunnel.

- **Mod id:** `loontail_minecraft_network`
- **Display name:** Loontail Minecraft Network
- **Loader:** Fabric first; the core logic is loader-agnostic so NeoForge/Forge
  can be added later.

## Architecture

```
src/main/java/com/loontail/network/
  core/                  ← loader-agnostic, pure JDK + Gson (no Minecraft imports)
    api/                 ← NetworkApiClient (async java.net.http) + DTOs
    model/               ← NetworkStatus, MinecraftSessionData
    session/             ← NetworkSessionManager (in-memory token)
    presence/            ← heartbeat + world-session lifecycle
    join/                ← join flow (joinable / inWorld)
    notifications/       ← local-only notification log
    signaling/           ← WebSocket client for server→client events
    relay/               ← TCP↔WebSocket tunnel (guest/host)
    LoontailNetwork      ← wires the services together
  fabric/                ← Fabric-specific glue
    client/              ← entrypoint, session read, UI, toasts, pause-menu button
```

UI, business logic and networking are separated; **all HTTP/WebSocket work is
async** and never blocks the game/render thread. The Minecraft **access token is
never read, sent or logged** — only UUID, username and account type are used.

## Build

Requires JDK 21 (the Gradle toolchain targets Java 21). From this folder:

```bash
# Generate the Gradle wrapper once (uses a locally installed Gradle 8.x):
gradle wrapper

# Then build the mod jar:
./gradlew build
# Run the client in a dev environment:
./gradlew runClient
```

The built jar lands in `build/libs/`. Drop it (plus Fabric API) into your
`.minecraft/mods` folder.

> Version pins live in [`gradle.properties`](gradle.properties)
> (`minecraft_version`, `yarn_mappings`, `loader_version`, `fabric_version`,
> `loom_version`). Bump the Yarn/Fabric API build numbers to the latest for
> 1.21.4 if Loom can't resolve them. `WorldConnector` uses the version-sensitive
> `ConnectScreen.connect` signature — re-check it if you change the Minecraft
> version.

## Configure the service URL

Resolution order (first match wins):

1. JVM system property `-Dloontail.network.serviceUrl=https://network.example.com`
2. Environment variable `LOONTAIL_NETWORK_SERVICE_URL`
3. Config file `config/loontail_minecraft_network.json` → `{ "serviceUrl": "..." }`
   (auto-created with the default on first run)
4. Default `http://localhost:8080`

The WebSocket URL (signaling + relay) is derived automatically
(`http→ws`, `https→wss`).

### Launcher integration

The `loontail-launcher` can drive any of the above — easiest is to pass
`-Dloontail.network.serviceUrl=<prod URL>` as a JVM arg, or to write the config
file into the instance's `config/` directory before launch. No mod changes are
needed for that.

## How it works

- At the **title screen** the mod reads the Minecraft session and calls
  `POST /users/bootstrap`, receiving a short-lived network session token, then
  opens the signaling WebSocket and starts a heartbeat.
- **Menu integration:** the Realms button (title) and the "Open to LAN" button
  (pause) are removed; a branded **Loontail Network** entry takes the Realms
  slot and appears in the pause menu, alongside **Manage World** while hosting.
- **Auto-hosting:** entering a singleplayer world publishes it to LAN
  automatically (once per world; configurable), then advertises a world session.
  Free-join (`joinable`) vs approval (`inWorld`) is toggled from World Management.
- The **Network hub** has four tabs — Friends, Find, Inbox, Activity — with
  search, friend requests, **Join** / **Ask to join**, **Invite**, and a live
  notifications feed.
- **World Management** (hosting only) lists connected players (kick, op/deop),
  manages invites (pending, friend-of-friend approvals, send new), and exposes
  session settings (free join, friend-of-friend policy, commands, player limit,
  stop hosting).
- **Invites:** the host can invite friends; under the friend-of-friend policy a
  trusted friend may invite their own friends — delivered directly if they're
  already the host's friend, otherwise held for host approval. Accepting an
  invite returns a join ticket; the rest of the join path is unchanged.
- Joining gets a join ticket and opens a guest tunnel on `127.0.0.1:<port>`;
  the mod Direct-Connects there and the service relays bytes to the host's world.
- Incoming friend/join requests and invites arrive as toasts and local
  notifications.

### Config (`config/loontail_minecraft_network.json`)

| Key | Default | Meaning |
|-----|---------|---------|
| `serviceUrl` | `http://localhost:8080` | Network service base URL |
| `autoOpenToLan` | `true` | Auto-publish singleplayer worlds to LAN on entry |
| `openToLanAllowCommands` | `false` | Whether the auto-published world allows commands |

## Notes

- Identity is taken from the Minecraft session (MVP). A modified client could
  spoof it; verified identity is out of scope for now (see the service README).
- Relay is a single tunnel per guest over WebSocket; a future raw-TCP path and
  multiplexing are noted as TODOs in `core/relay`.
