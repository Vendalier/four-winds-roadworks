# Server plans

## How do I move a plan to the server?

1. Press <kbd>Ctrl+S</kbd> in the [editor](editor.md). The `.roadplan` file appears in `config/fourwindsroadworks/plans`.
2. Copy it to the same folder on the server. Match the world preset, loader version and mod versions.
3. Set `level-seed` in `server.properties` to the seed in the plan. Start the server with a new world.

## Why didn’t my plan load?

The server only applies roads, settings and spawn to a new world with the same seed. If several plans match, it reads the most recently modified file.

## Startup paused at the preview

With `previewOnServer` enabled, the server waits for input. Open `fourwinds-preview.png` in the world folder. Enter `fourwinds preview create` in the console to continue or `fourwinds preview help` to list commands.

In game, operators can change settings with `/fourwinds config`.

## Rammers on a server

Players need permission to break and place blocks where they pave. To pause all rammers, use `/fourwinds rammers off`. The log at `logs/fourwinds-rammers.log` records who laid each stretch.

| Setting | Effect |
| --- | --- |
| `roadTools` | Enables rammers |
| `roadToolPaving` | Blocks per paving item, normally 1. Set to 0 for free paving. |
| `roadToolBudget` | Shared time allowance in microseconds per server tick |
| `roadToolSlowdown` | Average tick time in milliseconds above which rammers slow down |
| `roadToolLog` | Records rammer activity |
| `roadToolEarthworks` | Allows [cutting and filling slopes](rammers.md) |
