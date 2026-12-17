# Roads and bridges

## Where does this road go?

Signposts show the direction and distance in blocks. If there’s no sign, check the width of the road.

| Road | Width | Typical destination |
| --- | --- | --- |
| Track | 3 blocks | A temple, outpost or other landmark |
| Lane | 4 blocks | A nearby village or trunk road |
| Trunk road | 5 blocks | A crossroads or distant village |

## Where’s the bridge?

Look for a narrow stretch of river. At a shallow stream the road may cross a paved ford instead.

## Speed bonus

Walking or riding on a generated Four Winds road is 15% faster by default. Village streets, roads you lay with a rammer and roads built before 0.4.0 give no bonus. Set `roadSpeedBonus=0` to turn it off.

## Why are there only four main roads?

Minecraft 1.12.2 always uses the four-road layout. Older saves on 1.16.5 keep it too. For a network with crossroads on 1.16.5, create a new world with Four Winds 0.7.0.

## Turning off road generation

Set `roads=false` in `config/fourwindsroadworks.properties` before creating a world. You can still use [rammers](rammers.md).

On Minecraft 1.16.5 and later you can also pick **No roads** in the **Roads...** menu when you create the world.

## Where are my settings?

On 1.16.5 and later each world saves its settings in `data/fourwindsroadworks/settings.properties`. The file in `config` supplies the defaults. Pick your network density and destinations before exploring. Changes to roadside buildings only affect new chunks. See [server plans](server.md) for dedicated servers.

## Verges and buildings

Use `vergePlants` for plants and `roadLights` for lanterns. For moss and leaves on the outer stones, also enable `styles` and `vergeDetails`. TerraFirmaCraft ignores `vergeDetails`.

To keep the bridge and building designs from 0.6.1, turn off `newBuildings` when creating the world.



In a new world, roads heading towards the same village or crossroads can share a stretch and fork on dry land. Turn off `mergeRoads` before creation to keep separate routes. Worlds upgraded from 0.6.1 keep the earlier network.
