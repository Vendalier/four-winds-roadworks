# Mod Menu API stubs

Only the two interfaces of Mod Menu that the Fabric builds implement, so that they compile without Mod Menu. The Fabric
builds add this folder to their sources and leave its classes out of the jar: at run time the interfaces come from
Mod Menu itself, and without Mod Menu nothing loads the class that implements them.

- `com/terraformersmc/modmenu/api`: Mod Menu 3 and later (Minecraft 1.17 on).
- `io/github/prospector/modmenu/api`: Mod Menu 1.x for Minecraft 1.16.5.
