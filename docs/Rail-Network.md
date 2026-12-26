# Rail Network

Everything here is made of vanilla blocks. There is no signal block to craft: you build with banners, detector rails, powered rails and honeycomb.

## Coupling

Right-click a cart with a chain, then right-click the next one. Any chain works, copper included, and it hangs between the two carts. One chain is used per coupling.

Right-click a chain with an axe to cut it. You can also hit a cart: the axe cuts the side it lands on. The chain drops. The locomotive does not take the cart back.

Coupled carts stay together with or without a locomotive. Push one and the others follow, so you can sort carts by hand in a yard and hook the locomotive on last. Carts coupled in front of a locomotive are pushed, those behind are pulled.

A cart takes two couplings, a train takes one locomotive. A chain stretched beyond six blocks snaps and drops, and so do the chains of a cart you break.

A locomotive on a lit activator rail couples the free carts lined up behind it. These couplings use a rope instead of a chain, cost nothing and give nothing back.

Trains built before this version keep their carts, on ropes.

Trains cross portals whole, as long as rails carry on from the other side.

## Naming a train

Right-click a locomotive with a banner to fly it. The banner stands on the furnace, patterns included. Another banner replaces it and gives the first one back. Shears take it off. Breaking the locomotive drops it.

## Sorting trains

A detector rail with no banner beside it reacts to every cart, as in vanilla.

Stand a banner next to it, on any of its four sides, and it only reacts to trains flying the same banner. Colour and patterns both have to match. With several banners around the rail, any of them will do. The signal itself is the usual one, comparator output included.

The smallest junction needs no redstone dust:

1. Bring one line into a T made of regular rails.
2. Put a detector rail right before the T.
3. Stand a red banner beside the detector rail.

Red trains switch the T and take one branch. All the others take the other branch.

A junction holds its direction while a train is on it, then switches as soon as the last cart has left. A train is never cut in two. A single cart does not hold it.

## Stations

An unpowered powered rail stops the locomotive on its centre, whatever its speed, and puts out the engine. Power the rail and the train leaves. Locomotives see a station 24 blocks ahead.

Carts without a locomotive still brake on that rail as in vanilla.

## Weight

Longer trains take longer to reach full speed, but they all reach it. Time to 40 blocks/sec on copper, with empty carts:

| Carts | Seconds |
|---|---|
| 0 | 4 |
| 2 | 8 |
| 4 | 12 |
| 8 | 20 |
| 16 | 36 |

A full chest or hopper cart weighs half as much again as an empty one. Heavy trains also climb slower, but never roll back.

A locomotive pulls up to 16 carts. The `minecarts-overhaul:max_train_carts` game rule changes that, from 0 to 64.

## Trains without players

A lit locomotive keeps the chunks around it loaded, like a thrown ender pearl does, and lets go of them as it moves on. A train waiting in a station stays loaded for one minute, long enough for a clock or a detector to send it off. After that it sleeps until a player comes near.

Eight trains can do this at the same time. Set `minecarts-overhaul:max_self_loading_trains` to change the number, or to 0 to turn it off.

An empty server pauses after a minute by default. Set `pause-when-empty-seconds=-1` in `server.properties` if trains should run with nobody online.
