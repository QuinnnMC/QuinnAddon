# QuinnAddon Features
## Note that these might be buggy

## Modules

### Updated Speed Module  
Made best for the anticheat

### Updated Liquid Filler module  
<<<<<<< HEAD
Added some needed features  
-pause while eating  
-rendering  

### Bedrock Nuker  
-Mines bedrock around the player with a configurable range 

### AutoWeb  
-added some needed features such as pause while eating
=======
Added some needed features missing from the basic LiquidFiller module 

### AutoWeb+  
-added some needed features missing from the basic AutoWeb module
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae

### AntiPhase  
Places blocks at people's feet to prevent them from phasing into a block

### AutoTotem+
<<<<<<< HEAD
An AutoTotem but with the ability to throw xp bottles from your offhand to mend
=======
An AutoTotem but with the ability to throw xp bottles from your offhand to mend, gap mode, and shield mode, pearl, and antifaceplace blocks with built in safety features to prevent t-failing
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae

### Death Sounds
Plays a configurable sound upon a player dying in your render distance

<<<<<<< HEAD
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
=======
### Mass Insta Mine  
Abuses the packet limit to mine 50+ blocks a second in 1 tick  

### BetterTab+
Renders players in tab better, and with a LOT more customization

### AutoRegear & .invsave command
Save your inventory, and then use the module to automatically regear your inventory while in a fight

### .enemy command
Setting a player to an enemy will make your modules favor targeting that player in pvp

### Nametags+
Nametags, but with a lot more options to chose from

### Quinnn Theme
A pretty basic theme for meteor client but looks better than the normal one
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae
