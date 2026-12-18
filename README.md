# University-Access-Authorization-Algorithm-project-

CSC312 Algorithms, Spring 2026. Java.

Roles in a university inherit access from other roles. A directed edge `u → v` means role `u` inherits access from role `v`. This project finds, for every pair of roles, whether one can reach the other by following edges, directly or through a chain. The result is a reachability matrix (the transitive closure of the graph). For each query, the programs also print a witness path, which is one chain that proves a yes answer.

Three methods solve the same problem:

- **Brute force** (`src/BruteForce.java`): tries every simple chain from each role.
- **Greedy** (`src/GreedyDijkstra.java`): runs Dijkstra from each role with unit edge costs.
- **Dynamic programming** (`src/WarshallDP.java`): Warshall's algorithm, adding one middle role at a time.

## Repository layout

```
src/        Java source: the three algorithms and the input generator
inputs/     sample.txt and test graphs (cycle case, random, complete)
demo/       index.html, a live demo that runs in the browser
docs/       report.docx, my_file.md, read.md, HOW_THE_SRC_WAS_MADE.md
charts/     the two chart images used in the report
README.md   this file
```

## Requirements

Java 11 or newer, with the JDK so that `javac` is available. Tested with JDK 21.

## Compile

From the repository root:

```bash
cd src
javac *.java
```

This creates `.class` files inside `src/`.

## Run

From inside `src/`, pass the input file by its path in `inputs/`:

```bash
java BruteForce ../inputs/sample.txt
java GreedyDijkstra ../inputs/sample.txt
java WarshallDP ../inputs/sample.txt
```

Each program prints the number of roles and edges, the execution time in milliseconds, the objective value (the number of reachable ordered pairs, not counting the diagonal), the reachability matrix for up to 20 roles, and the answer and witness path for each `QUERY` line. Brute force stops after 5 minutes and prints a timeout message instead of a result.

Running any program with no argument prints a usage message. A missing file or a bad input prints an error with the line number and exits with status 1.

## Input format

```
# lines starting with # are comments
ROLES A B C D          <- all role names, required, must come first
EDGES 3                <- number of edge lines that follow, checked
A B                    <- A inherits access from B
B C
C D
QUERY A D              <- optional, prints a witness path
QUERY D A
```

Role names must be declared in `ROLES` before they are used. Edge lines must have exactly two names. The parser rejects duplicate roles, unknown roles, malformed lines, and an `EDGES` count that does not match the edges present. Self-loops, duplicate edges, graphs with no edges, and cycles are accepted.

## Generate inputs

```bash
cd src
java GenerateInput <roles> <edges> <seed> <output-file>
java GenerateInput 20 40 7 ../inputs/test20.txt
```

The same seed always produces the same graph, so results can be reproduced.

## Live demo

Open `demo/index.html` in a web browser. Paste or edit a graph in the input format, choose a method (or all three), and press Run. The page shows each method's matrix, witness paths, and timing, and checks whether the matrices agree. Brute force runs in a background worker with a time limit, so a slow case reports a timeout without freezing the page. The page also shows a chart of measured times for complete graphs with 7 to 12 roles.

## Results

All three methods produced identical reachability matrices on every input tested: the sample, a cycle case, random graphs with 8, 12 and 15 roles, and complete graphs with 7 to 12 roles. On complete graphs, brute force time grows by about a factor of ten per extra role, while greedy and Warshall stay in single-digit milliseconds. The full tables, traces, and charts are in `docs/report.docx`.

## Known limits

The 5-minute brute-force timeout is written but has not yet been triggered in testing, since that needs a complete graph with about 13 or more roles. Times are from single runs on one machine and will vary.
