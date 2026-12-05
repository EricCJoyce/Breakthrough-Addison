# [Breakthrough](https://www.ericjoycefilm.com/wastesoftime/boardgames/breakthrough-addison/)
Notes on the creation of Breakthrough (by Addison) 

## Docker container to compile Java to WebAssembly
We wish to have means to compile Java code into WebAssembly modules that handle game-compute on the front-end. Since this is a specialized, project-specific use-case, I do not want to modify my system's usual toolchains. 

Therefore, create a Docker container to compile WebAssembly modules. Leave the rest of my system alone.
```
sudo docker build -t java-wasm .
```

Confirm its existence.
```
sudo docker images
```

When you choose to, kill the container.
```
sudo docker image rm java-wasm
```

## Compilation
This single call from the directory containing `src` produces everything we'll need for this project.
```
sudo docker run --rm -v "$PWD":/project -v "$HOME/.m2":/root/.m2 java-wasm clean package
```

Next to `src`, you should see the following sub-tree:
```
target/
 +---classes/
 |    +---org/
 |         +---breakthrough/
 |              +---cli/
 |              |    +---GameLogicCli.class
 |              +---core/
 |              |    +---GameEncoding.class
 |              |    +---GameLogic.class
 |              |    +---GameState.class
 |              |    +---Move.class
 |              +---eval/
 |              |    +---CushingEvaluator.class
 |              |    +---CushingNetwork.class
 |              |    +---CushingSpec.class
 |              |    +---CushingWeights.class
 |              |    +---FeatureEncoding.class
 |              |    +---FeatureScratch.class
 |              |    +---FeatureSpec.class
 |              +---wasm/
 |                   +---CushingEvaluationWasm.class
 |                   +---GameLogicWasm.class
 +---generated/
 |    +---wasm/
 |         +---teavm-wasm-runtime.js
 |         +---teavm/
 |              +---gamelogic.wasm
 |              +---eval.wasm
 +---generated-sources/
 |    +---annotations/
 +---maven-archiver/
 |    +---pom.properties
 +---maven-status/
 |    +---maven-compiler-plugin/
 |         +---compile/
 |              +---default-compile/
 |                   +---createdFiles.lst
 |                   +---inputFiles.lst
 +---breakthrough-cli.jar
```

## Client-facing game logic module
This WebAssembly module stores the current state of the game in progress and answers queries from the client-side such as which pieces can move where.

### Game-Logic Module

![Game Logic Schema](Game_Logic_Schema.png)

The **game-logic module** has *two* outward-facing buffers:
- `currentState` is `_GAMESTATE_BYTE_SIZE` bytes long. It encodes the current state of the game.
- `movesBuffer` is `_MAX_NUM_TARGETS` bytes long.

## Citation
If this code was helpful to you, please cite this repository.

```
@misc{breakthrough-addison,
  title={Addison's Breakthrough in Java},
  author={Eric C. Joyce},
  year={2026},
  publisher={Github},
  journal={GitHub repository},
  howpublished={\url{https://github.com/EricCJoyce/Breakthrough-Addison}}
}
```
