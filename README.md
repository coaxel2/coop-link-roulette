<h1 align="center">Coop Link Roulette</h1>

<p align="center">The randomizer of <a href="https://github.com/coaxel2/coop-link-releases">Coop Link</a>: two players get the very same randomized Pokémon game, so they can play a randomized run together online.</p>

**Coop Link Roulette is a fork of the [Universal Pokemon Randomizer ZX](https://github.com/Ajarmar/universal-pokemon-randomizer-zx) 4.6.1**
by Ajarmar, itself based on the Universal Pokemon Randomizer by Dabomstew. All credit for the randomizer goes to them.
It stays under the same licence, the GNU GPL v3 (see `LICENSE.txt`).

What Coop Link Roulette adds: `coop-link/CoopRando.java`, a small command line front end that builds the
settings from a short option list and imposes the seed, so both players build the same ROM, and that
computes the level caps per badge for the Soul Link and level cap mods.

```
javac --release 8 -cp PokeRandoZX.jar -d out coop-link/CoopRando.java
jar cf CoopRando.jar -C out .
java -cp PokeRandoZX.jar:CoopRando.jar CoopRando --in <rom> --out <rom> --seed <n> --opts starters,wild,trainers
```

No game, ROM or save is included or distributed. You need your own legally dumped games.
Coop Link is a fan project, not affiliated with or endorsed by Nintendo, Game Freak or The Pokémon Company.

> **FR** : Coop Link Roulette est le randomiseur de Coop Link, un fork d'Universal Pokemon Randomizer ZX 4.6.1
> sous licence GPL v3. Les deux joueurs obtiennent exactement le même jeu randomisé.

<hr>

Universal Pokemon Randomizer ZX by Ajarmar

With significant contributions from darkeye, cleartonic

Based on the Universal Pokemon Randomizer by Dabomstew

# Info

This fork was originally made to make some minor tweaks and fixes, but became a bit more ambitious since 2020. There are several new features and supported games (including 3DS games) compared to the original Universal Pokemon Randomizer.

Have a look at the [release page](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/releases) for changelogs and downloads.

# Contributing

If you want to contribute something to the codebase, we'd recommend creating an issue for it first (using the`Contribution Idea` template). This way, we can discuss whether or not it's a good fit for the randomizer before you put in the work to implement it. This is just to save you time in the event that we don't think it's something we want to accept.

See [the Wiki Page](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/wiki/Building-Universal-Pokemon-Randomizer-ZX) for setting up to build/test locally.

### What is a good fit for the randomizer?

In general, we try to make settings as universal as possible. This means that it preferably should work in as many games as possible, and also that it's something that many people will find useful. If the setting is very niche, it will mostly just bloat the GUI.

If your idea is a change to an existing setting rather than a new setting, it needs to be well motivated.

# Feature requests

We do not take feature requests.

# Bug reports

If you encounter something that seems to be a bug, submit an issue using the `Bug Report` issue template.

# Other problems

If you have problems using the randomizer, it could be because of some problem with Java or your operating system. **If you have problems with starting the randomizer specifically, [read this page first before creating an issue.](https://github.com/Ajarmar/universal-pokemon-randomizer-zx/wiki/About-Java)** If that page does not solve your problem, submit an issue using the `Need Help` issue template.
