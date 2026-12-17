# Road editor

## How do I add a road?

The map opens before world creation if `previewNewWorlds` is on. In an existing world, use a [rammer](rammers.md).

1. Press <kbd>R</kbd>. Choose <kbd>1</kbd> for a track, <kbd>2</kbd> for a lane or <kbd>3</kbd> for a trunk road.
2. Click a village, a road or a spot on dry land.
3. Check where the dotted line snaps, then click the end of the route.

[![The road on the map](../assets/editor-en.png)](../assets/editor-en.png)

## How do I move a bend?

Press **V** and select a road. Click the plus on a dry stretch, then drag the new control point. Right-click a point to remove it. The editor checks the new route before replacing the original.

[![The roads fork on the riverbank](../../docs/gallery/fork.jpg)](../../docs/gallery/README.md#road-editor)

## Why can’t the editor find a route?

Check the straight-line distance in the tooltip. It must be between 24 and 3,200 blocks. If the search fails, the start stays selected. Try an end closer to the start or on the same riverbank.

## Undoing and removing roads

| Action | Control |
| --- | --- |
| Drop the starting point | Right-click or <kbd>Esc</kbd> |
| Undo | <kbd>Ctrl+Z</kbd> |
| Redo | <kbd>Ctrl+Y</kbd> |
| Remove a road | <kbd>X</kbd>, then click the road |

If you have a start selected, <kbd>Ctrl+Z</kbd> clears it first. Press again to undo the previous edit.

## Choosing spawn

Press <kbd>P</kbd> and click on land. <kbd>Home</kbd> centres the map on spawn. Drag with the middle mouse button to pan and scroll to zoom.

## Saving a plan

Create World applies your changes. Back discards the temporary world. To export a plan for a [dedicated server](server.md), press <kbd>Ctrl+S</kbd> before leaving.
