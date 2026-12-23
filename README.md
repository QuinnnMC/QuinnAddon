# QuinnAddon Features
## Note that these might be buggy

## Modules

### Updated Speed Module  
Made best for the anticheat

### Updated Liquid Filler module  
Added some needed features  
-pause while eating  
-rendering  

### Bedrock Nuker  
-Mines bedrock around the player with a configurable range 

### AutoWeb  
-added some needed features such as pause while eating

### AntiPhase  
Places blocks at people's feet to prevent them from phasing into a block

### AutoTotem+
An AutoTotem but with the ability to throw xp bottles from your offhand to mend

### Death Sounds
Plays a configurable sound upon a player dying in your render distance

### Log Stripper
Automatically places strips and breaks a log all in one module

### Surround
A recoded version of surround that adds a few extra settings


## Nametags+ notes
- Dropped-item and ender-pearl labels use Minecraft's entity nametag renderer. Nametags+ customizes those labels instead of drawing a second copy.
- Player nametags are drawn by Nametags+ above the player's full model. Player Scale controls the player label projection and scale.
- Show Own Equipment controls whether your armor and hand items are displayed above your own nametag. Your own nametag can still render while Meteor Freecam is active.

## Enemy command compatibility
The `.enemy` command maintains a client-side enemy list. Nametags+ can mark listed players with `[E]`, and the notifier can announce when a listed player enters render distance. This does **not** automatically make Meteor's Crystal Aura, AutoTrap, AutoWeb, or other combat modules target those players. Those modules need their own explicit integration with QuinnAddon's enemy list; behavior can vary by module and addon/version. Do not assume `.enemy` changes targeting in Meteor modules unless that integration is specifically documented.
