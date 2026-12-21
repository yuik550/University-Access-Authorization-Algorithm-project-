import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * University Access Authorization (CSC312 Algorithms, Spring 2026).
 *
 * Computes the reachability matrix (transitive closure) of a role inheritance graph.
 * An edge "A B" means role A inherits access from role B.
 *
 * Methods:
 *   1. Brute Force                          (simple chain enumeration)
 *   2. Greedy (Repeated Dijkstra)           (one Dijkstra run per starting role)
 *   3. Dynamic Programming (Warshall)       (stage-by-stage closure with next-hop table)
 *
 * Input file format (unchanged from the original program):
 *   # comment
 *   ROLES A B C D
 *   EDGES 3              (number of inheritance edges that follow; checked against the file)
 *   A B                  (A inherits access from B)
 *   B C
 *   C D
 *   QUERY A D            (optional: asks for a yes/no answer and a witness chain)
 *
 * Usage:  java UniversityAccessAuthorization [input.txt]
 *         (with no argument, the sample from Section 1 of the report is used)
 */
public class UniversityAccessAuthorization {

    static final int TIMEOUT_MINUTES = 5;
    static final int MAX_PRINTED_ROLES = 20;

    // Sample from Section 1 of the report: A -> B -> C -> D.
    static final String SAMPLE = String.join("\n",
            "# sample from Section 1 of the report",
            "ROLES A B C D",
            "EDGES 3",
            "A B",
            "B C",
            "C D",
            "QUERY A D",
            "QUERY D A",
            "QUERY A A") + "\n";

    /** A method takes the inheritance matrix and returns the reachability matrix. */
    interface ReachabilityMethod {
        boolean[][] solve(boolean[][] inherits, int n, int[][] queryIndex, List<Integer>[] witnessPaths);
    }

    public static void main(String[] args) throws IOException {
        Path input;
        if (args.length == 1) {
            input = Paths.get(args[0]);
        } else {
            input = Files.createTempFile("sample", ".txt");
            Files.writeString(input, SAMPLE);
        }

        System.out.println("=== 1. Brute Force ===");
        runMethod("Brute Force (simple chain enumeration)", UniversityAccessAuthorization::bruteForce, input);

        System.out.println("\n=== 2. Greedy (Repeated Dijkstra) ===");
        runMethod("Greedy (Repeated Dijkstra, unit edge costs)",
                UniversityAccessAuthorization::greedyRepeatedDijkstra, input);

        System.out.println("\n=== 3. Dynamic Programming (Warshall) ===");
        runMethod("Dynamic Programming (Warshall)",
                UniversityAccessAuthorization::dynamicProgrammingWarshall, input);
    }

    // =====================================================================
    // Input
    // =====================================================================
    static class RoleGraph {
        final List<String> roles = new ArrayList<>();
        final Map<String, Integer> roleIndex = new HashMap<>();
        final List<int[]> inheritanceEdges = new ArrayList<>();
        final List<int[]> queries = new ArrayList<>();

        static RoleGraph parse(Path file) throws IOException {
            RoleGraph graph = new RoleGraph();
            int declaredEdges = -1;
            List<String> lines = Files.readAllLines(file);
            for (int lineNo = 1; lineNo <= lines.size(); lineNo++) {
                String line = lines.get(lineNo - 1).trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] tokens = line.split("\\s+");
                String keyword = tokens[0].toUpperCase();

                if (keyword.equals("ROLES")) {
                    for (int i = 1; i < tokens.length; i++) {
                        if (graph.roleIndex.containsKey(tokens[i]))
                            throw new IllegalArgumentException("line " + lineNo + ": duplicate role '" + tokens[i] + "'");
                        graph.roleIndex.put(tokens[i], graph.roles.size());
                        graph.roles.add(tokens[i]);
                    }
                } else if (keyword.equals("EDGES")) {
                    if (tokens.length != 2)
                        throw new IllegalArgumentException("line " + lineNo + ": expected 'EDGES <count>'");
                    declaredEdges = Integer.parseInt(tokens[1]);
                } else if (keyword.equals("QUERY")) {
                    if (tokens.length != 3)
                        throw new IllegalArgumentException("line " + lineNo + ": expected 'QUERY <from> <to>'");
                    graph.queries.add(new int[]{graph.lookup(tokens[1], lineNo), graph.lookup(tokens[2], lineNo)});
                } else {
                    if (tokens.length != 2)
                        throw new IllegalArgumentException("line " + lineNo + ": expected inheritance edge 'u v', got: " + line);
                    graph.inheritanceEdges.add(new int[]{graph.lookup(tokens[0], lineNo), graph.lookup(tokens[1], lineNo)});
                }
            }
            if (graph.roles.isEmpty()) throw new IllegalArgumentException("no ROLES line found");
            if (declaredEdges >= 0 && declaredEdges != graph.inheritanceEdges.size())
                throw new IllegalArgumentException("EDGES declares " + declaredEdges
                        + " but found " + graph.inheritanceEdges.size());
            return graph;
        }

        int lookup(String name, int lineNo) {
            Integer index = roleIndex.get(name);
            if (index == null) throw new IllegalArgumentException("line " + lineNo + ": unknown role '" + name + "'");
            return index;
        }
    }

    // =====================================================================
    // Shared runner: parse, run one method with a timeout, print the results
    // =====================================================================
    @SuppressWarnings("unchecked")
    static void runMethod(String title, ReachabilityMethod method, Path file) {
        try {
            RoleGraph graph = RoleGraph.parse(file);
            int n = graph.roles.size();

            boolean[][] inherits = new boolean[n][n];
            for (int[] edge : graph.inheritanceEdges) inherits[edge[0]][edge[1]] = true;

            int[][] queries = graph.queries.toArray(new int[0][]);
            List<Integer>[] witnessPaths = new List[queries.length];
            int[][] queryIndex = new int[n][n];
            for (int[] row : queryIndex) Arrays.fill(row, -1);
            for (int q = 0; q < queries.length; q++) {
                int from = queries[q][0], to = queries[q][1];
                if (from == to) witnessPaths[q] = new ArrayList<>(List.of(from));
                else if (queryIndex[from][to] < 0) queryIndex[from][to] = q;
            }

            ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                return t;
            });
            long startNs = System.nanoTime();
            Future<boolean[][]> future = pool.submit(() -> method.solve(inherits, n, queryIndex, witnessPaths));
            boolean[][] reachable = null;
            try {
                reachable = future.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
            } catch (TimeoutException e) {
                future.cancel(true);
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("Error while running algorithm: " + e);
                return;
            } finally {
                pool.shutdownNow();
            }
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

            System.out.println("Algorithm: " + title);
            System.out.println("Roles: " + n + ", directed edges: " + graph.inheritanceEdges.size());
            if (reachable == null) {
                System.out.println("TIMEOUT: stopped after " + TIMEOUT_MINUTES + " minutes. No full result.");
                return;
            }
            System.out.println("Execution time: " + elapsedMs + " ms");
            System.out.println("Objective value (reachable pairs, i != j): " + countReachablePairs(reachable));
            System.out.println("\nReachability matrix:");
            printReachabilityMatrix(graph.roles, reachable);
            printQueries(graph, queries, reachable, witnessPaths);
        } catch (NoSuchFileException e) {
            System.err.println("Error: file not found: " + e.getFile());
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
        }
    }

    // =====================================================================
    // Output helpers
    // =====================================================================
    static long countReachablePairs(boolean[][] reachable) {
        long count = 0;
        for (int i = 0; i < reachable.length; i++)
            for (int j = 0; j < reachable.length; j++)
                if (i != j && reachable[i][j]) count++;
        return count;
    }

    static void printReachabilityMatrix(List<String> roles, boolean[][] reachable) {
        int n = roles.size();
        if (n > MAX_PRINTED_ROLES) {
            System.out.println("(matrix not printed: more than " + MAX_PRINTED_ROLES + " roles)");
            return;
        }
        System.out.print("     ");
        for (String role : roles) System.out.printf("%-3s", role);
        System.out.println();
        for (int i = 0; i < n; i++) {
            System.out.printf("%-5s", roles.get(i));
            for (int j = 0; j < n; j++) System.out.printf("%-3s", reachable[i][j] ? "1" : "0");
            System.out.println();
        }
    }

    static String witnessText(List<String> roles, List<Integer> path) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < path.size(); i++) {
            if (i > 0) text.append(" -> ");
            text.append(roles.get(path.get(i)));
        }
        return text.toString();
    }

    static void printQueries(RoleGraph graph, int[][] queries, boolean[][] reachable, List<Integer>[] witnessPaths) {
        System.out.println("\nQueries:");
        for (int q = 0; q < queries.length; q++) {
            int from = queries[q][0], to = queries[q][1];
            String label = graph.roles.get(from) + " -> " + graph.roles.get(to);
            if (!reachable[from][to]) {
                System.out.println(label + ": NO");
                continue;
            }
            List<Integer> witness = witnessPaths[q];
            for (int p = 0; p < q && witness == null; p++)
                if (queries[p][0] == from && queries[p][1] == to) witness = witnessPaths[p];
            System.out.println(label + ": YES  witness: "
                    + (witness == null ? "(not recorded)" : witnessText(graph.roles, witness)));
        }
    }

    // =====================================================================
    // Method 1: Brute Force (report Section 2)
    // =====================================================================
    static boolean[][] bruteForce(boolean[][] inherits, int n, int[][] queryIndex, List<Integer>[] witnessPaths) {
        boolean[][] reachable = new boolean[n][n];
        for (int start = 0; start < n; start++) {
            boolean[] onChain = new boolean[n];
            Deque<Integer> chain = new ArrayDeque<>();
            chain.addLast(start);
            onChain[start] = true;
            exploreChains(start, start, inherits, n, onChain, chain, reachable, queryIndex, witnessPaths);
            reachable[start][start] = true; // every role reaches itself
        }
        return reachable;
    }

    static void exploreChains(int start, int current, boolean[][] inherits, int n, boolean[] onChain,
                              Deque<Integer> chain, boolean[][] reachable, int[][] queryIndex,
                              List<Integer>[] witnessPaths) {
        if (Thread.currentThread().isInterrupted()) return;
        for (int next = 0; next < n; next++) {
            if (!inherits[current][next] || onChain[next]) continue;
            chain.addLast(next);
            if (!reachable[start][next]) {
                reachable[start][next] = true;
                if (queryIndex[start][next] >= 0)
                    witnessPaths[queryIndex[start][next]] = new ArrayList<>(chain);
            }
            onChain[next] = true;
            exploreChains(start, next, inherits, n, onChain, chain, reachable, queryIndex, witnessPaths);
            onChain[next] = false;
            chain.removeLast();
        }
    }

    // =====================================================================
    // Method 2: Greedy (Repeated Dijkstra) (report Section 3)
    // =====================================================================
    static boolean[][] greedyRepeatedDijkstra(boolean[][] inherits, int n, int[][] queryIndex,
                                              List<Integer>[] witnessPaths) {
        boolean[][] reachable = new boolean[n][n];
        final int INFINITY = Integer.MAX_VALUE;
        for (int start = 0; start < n; start++) {
            int[] distance = new int[n];
            Arrays.fill(distance, INFINITY);
            int[] parent = new int[n];
            Arrays.fill(parent, -1);
            distance[start] = 0;

            PriorityQueue<int[]> queue = new PriorityQueue<>(Comparator.comparingInt(entry -> entry[0]));
            queue.add(new int[]{0, start});
            while (!queue.isEmpty()) {
                if (Thread.currentThread().isInterrupted()) return reachable;
                int[] entry = queue.poll();
                int u = entry[1];
                if (entry[0] > distance[u]) continue; // stale entry
                for (int v = 0; v < n; v++) {
                    if (!inherits[u][v]) continue;
                    int candidate = distance[u] + 1;
                    if (candidate < distance[v]) {
                        distance[v] = candidate;
                        parent[v] = u;
                        queue.add(new int[]{candidate, v});
                    }
                }
            }

            for (int target = 0; target < n; target++) {
                if (distance[target] == INFINITY) continue;
                reachable[start][target] = true;
                if (queryIndex[start][target] >= 0)
                    witnessPaths[queryIndex[start][target]] = witnessFromParents(parent, start, target);
            }
        }
        return reachable;
    }

    static List<Integer> witnessFromParents(int[] parent, int start, int target) {
        LinkedList<Integer> path = new LinkedList<>();
        for (int cur = target; cur != -1; cur = parent[cur]) {
            path.addFirst(cur);
            if (cur == start) break;
        }
        return new ArrayList<>(path);
    }

    // =====================================================================
    // Method 3: Dynamic Programming (Warshall) (report Section 4)
    // =====================================================================
    static boolean[][] dynamicProgrammingWarshall(boolean[][] inherits, int n, int[][] queryIndex,
                                                  List<Integer>[] witnessPaths) {
        boolean[][] closure = new boolean[n][n];
        int[][] nextHop = new int[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                closure[i][j] = inherits[i][j] || i == j;
                nextHop[i][j] = (i == j) ? i : (inherits[i][j] ? j : -1);
            }

        for (int k = 0; k < n; k++)
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (!closure[i][j] && closure[i][k] && closure[k][j]) {
                        closure[i][j] = true;
                        nextHop[i][j] = nextHop[i][k];
                    }

        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                if (queryIndex[i][j] >= 0 && closure[i][j])
                    witnessPaths[queryIndex[i][j]] = witnessFromNextHops(nextHop, i, j);
        return closure;
    }

    static List<Integer> witnessFromNextHops(int[][] nextHop, int from, int to) {
        List<Integer> path = new ArrayList<>();
        path.add(from);
        int cur = from;
        while (cur != to) {
            cur = nextHop[cur][to];
            path.add(cur);
        }
        return path;
    }
}
