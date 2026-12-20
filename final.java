import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class Main {

    // Built-in sample input, used when no file path is given.
    static final String SAMPLE = String.join("\n",
            "# sample graph",
            "ROLES Student Staff Admin Guest",
            "EDGES 3",
            "Student Staff",
            "Staff Admin",
            "Guest Student",
            "QUERY Guest Admin",
            "QUERY Admin Student") + "\n";

    public static void main(String[] args) throws IOException {
        String path;
        if (args.length == 1) {
            path = args[0];
        } else {
            Path tmp = Files.createTempFile("sample", ".txt");
            Files.writeString(tmp, SAMPLE);
            path = tmp.toString();
        }

        String[] fileArg = { path };

        System.out.println("=== 1. Brute force ===");
        BruteForce.run(fileArg);

        System.out.println("\n=== 2. Greedy (Dijkstra) ===");
        GreedyDijkstra.run(fileArg);

        System.out.println("\n=== 3. Warshall DP ===");
        WarshallDP.run(fileArg);
    }

    // =====================================================================
    // Method 1: Brute force
    // =====================================================================
    static class BruteForce {

        static final int TIMEOUT_MINUTES = 5;

        static class Graph {
            final List<String> roles = new ArrayList<>();
            final Map<String, Integer> index = new HashMap<>();
            final List<int[]> edges = new ArrayList<>();
            final List<int[]> queries = new ArrayList<>();
        }

        static Graph parse(Path file) throws IOException {
            Graph g = new Graph();
            int expectedEdges = -1;
            List<String> lines = Files.readAllLines(file);
            for (int ln = 1; ln <= lines.size(); ln++) {
                String line = lines.get(ln - 1).trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                String key = t[0].toUpperCase();
                if (key.equals("ROLES")) {
                    for (int i = 1; i < t.length; i++) {
                        if (g.index.containsKey(t[i]))
                            throw new IllegalArgumentException("line " + ln + ": duplicate role '" + t[i] + "'");
                        g.index.put(t[i], g.roles.size());
                        g.roles.add(t[i]);
                    }
                } else if (key.equals("EDGES")) {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected 'EDGES <count>'");
                    expectedEdges = Integer.parseInt(t[1]);
                } else if (key.equals("QUERY")) {
                    if (t.length != 3) throw new IllegalArgumentException("line " + ln + ": expected 'QUERY <from> <to>'");
                    g.queries.add(new int[]{lookup(g, t[1], ln), lookup(g, t[2], ln)});
                } else {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected edge 'u v', got: " + line);
                    g.edges.add(new int[]{lookup(g, t[0], ln), lookup(g, t[1], ln)});
                }
            }
            if (g.roles.isEmpty()) throw new IllegalArgumentException("no ROLES line found");
            if (expectedEdges >= 0 && expectedEdges != g.edges.size())
                throw new IllegalArgumentException("EDGES declares " + expectedEdges + " but found " + g.edges.size());
            return g;
        }

        static int lookup(Graph g, String name, int ln) {
            Integer i = g.index.get(name);
            if (i == null) throw new IllegalArgumentException("line " + ln + ": unknown role '" + name + "'");
            return i;
        }

        static boolean[][] solve(boolean[][] adj, int n, int[][] qIdx, List<Integer>[] qp) {
            boolean[][] reach = new boolean[n][n];
            for (int s = 0; s < n; s++) {
                boolean[] onPath = new boolean[n];
                Deque<Integer> path = new ArrayDeque<>();
                path.addLast(s);
                onPath[s] = true;
                dfs(s, s, adj, n, onPath, path, reach, qIdx, qp);
                reach[s][s] = true;
            }
            return reach;
        }

        static void dfs(int s, int u, boolean[][] adj, int n, boolean[] onPath, Deque<Integer> path,
                        boolean[][] reach, int[][] qIdx, List<Integer>[] qp) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int v = 0; v < n; v++) {
                if (!adj[u][v] || onPath[v]) continue;
                path.addLast(v);
                if (!reach[s][v]) {
                    reach[s][v] = true;
                    if (qIdx[s][v] >= 0) qp[qIdx[s][v]] = new ArrayList<>(path);
                }
                onPath[v] = true;
                dfs(s, v, adj, n, onPath, path, reach, qIdx, qp);
                onPath[v] = false;
                path.removeLast();
            }
        }

        static String pathString(List<String> roles, List<Integer> path) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < path.size(); i++) {
                if (i > 0) sb.append(" -> ");
                sb.append(roles.get(path.get(i)));
            }
            return sb.toString();
        }

        static long countPairs(boolean[][] r) {
            long c = 0;
            for (int i = 0; i < r.length; i++)
                for (int j = 0; j < r.length; j++)
                    if (i != j && r[i][j]) c++;
            return c;
        }

        static void printMatrix(List<String> roles, boolean[][] r) {
            int n = roles.size();
            if (n > 20) { System.out.println("(matrix not printed: more than 20 roles)"); return; }
            System.out.print("     ");
            for (String s : roles) System.out.printf("%-3s", s);
            System.out.println();
            for (int i = 0; i < n; i++) {
                System.out.printf("%-5s", roles.get(i));
                for (int j = 0; j < n; j++) System.out.printf("%-3s", r[i][j] ? "1" : "0");
                System.out.println();
            }
        }

        static void printQueries(Graph g, int[][] queries, boolean[][] reach, List<Integer>[] qp) {
            System.out.println("\nQueries:");
            for (int q = 0; q < queries.length; q++) {
                int a = queries[q][0], b = queries[q][1];
                String name = g.roles.get(a) + " -> " + g.roles.get(b);
                if (!reach[a][b]) { System.out.println(name + ": NO"); continue; }
                List<Integer> w = qp[q];
                for (int p = 0; p < q && w == null; p++)
                    if (queries[p][0] == a && queries[p][1] == b) w = qp[p];
                System.out.println(name + ": YES  witness: " + (w == null ? "(not recorded)" : pathString(g.roles, w)));
            }
        }

        @SuppressWarnings("unchecked")
        static void run(String[] args) {
            try {
                if (args.length != 1) {
                    System.out.println("Usage: BruteForce <input.txt>");
                    return;
                }
                Graph g = parse(Paths.get(args[0]));
                int n = g.roles.size();
                boolean[][] adj = new boolean[n][n];
                for (int[] e : g.edges) adj[e[0]][e[1]] = true;

                int[][] queries = g.queries.toArray(new int[0][]);
                List<Integer>[] qp = new List[queries.length];
                int[][] qIdx = new int[n][n];
                for (int[] row : qIdx) Arrays.fill(row, -1);
                for (int q = 0; q < queries.length; q++) {
                    int a = queries[q][0], b = queries[q][1];
                    if (a == b) qp[q] = new ArrayList<>(List.of(a));
                    else if (qIdx[a][b] < 0) qIdx[a][b] = q;
                }

                ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r);
                    t.setDaemon(true);
                    return t;
                });
                long t0 = System.nanoTime();
                Future<boolean[][]> fut = pool.submit(() -> solve(adj, n, qIdx, qp));
                boolean[][] reach = null;
                try {
                    reach = fut.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
                } catch (TimeoutException e) {
                    fut.cancel(true);
                } catch (InterruptedException | ExecutionException e) {
                    System.err.println("Error while running algorithm: " + e);
                    return;
                } finally {
                    pool.shutdownNow();
                }
                long ms = (System.nanoTime() - t0) / 1_000_000;

                System.out.println("Algorithm: Brute Force (simple path enumeration)");
                System.out.println("Roles: " + n + ", directed edges: " + g.edges.size());
                if (reach == null) {
                    System.out.println("TIMEOUT: stopped after " + TIMEOUT_MINUTES + " minutes. No full result.");
                    return;
                }
                System.out.println("Execution time: " + ms + " ms");
                System.out.println("Objective value (reachable ordered pairs, i != j): " + countPairs(reach));
                System.out.println("\nReachability matrix:");
                printMatrix(g.roles, reach);
                printQueries(g, queries, reach, qp);
            } catch (NoSuchFileException e) {
                System.err.println("Error: file not found: " + e.getFile());
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Error: " + e.getMessage());
            }
        }
    }

    // =====================================================================
    // Method 2: Greedy (repeated Dijkstra with unit edge costs)
    // =====================================================================
    static class GreedyDijkstra {

        static final int TIMEOUT_MINUTES = 5;

        static class Graph {
            final List<String> roles = new ArrayList<>();
            final Map<String, Integer> index = new HashMap<>();
            final List<int[]> edges = new ArrayList<>();
            final List<int[]> queries = new ArrayList<>();
        }

        static Graph parse(Path file) throws IOException {
            Graph g = new Graph();
            int expectedEdges = -1;
            List<String> lines = Files.readAllLines(file);
            for (int ln = 1; ln <= lines.size(); ln++) {
                String line = lines.get(ln - 1).trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                String key = t[0].toUpperCase();
                if (key.equals("ROLES")) {
                    for (int i = 1; i < t.length; i++) {
                        if (g.index.containsKey(t[i]))
                            throw new IllegalArgumentException("line " + ln + ": duplicate role '" + t[i] + "'");
                        g.index.put(t[i], g.roles.size());
                        g.roles.add(t[i]);
                    }
                } else if (key.equals("EDGES")) {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected 'EDGES <count>'");
                    expectedEdges = Integer.parseInt(t[1]);
                } else if (key.equals("QUERY")) {
                    if (t.length != 3) throw new IllegalArgumentException("line " + ln + ": expected 'QUERY <from> <to>'");
                    g.queries.add(new int[]{lookup(g, t[1], ln), lookup(g, t[2], ln)});
                } else {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected edge 'u v', got: " + line);
                    g.edges.add(new int[]{lookup(g, t[0], ln), lookup(g, t[1], ln)});
                }
            }
            if (g.roles.isEmpty()) throw new IllegalArgumentException("no ROLES line found");
            if (expectedEdges >= 0 && expectedEdges != g.edges.size())
                throw new IllegalArgumentException("EDGES declares " + expectedEdges + " but found " + g.edges.size());
            return g;
        }

        static int lookup(Graph g, String name, int ln) {
            Integer i = g.index.get(name);
            if (i == null) throw new IllegalArgumentException("line " + ln + ": unknown role '" + name + "'");
            return i;
        }

        static boolean[][] solve(boolean[][] adj, int n, int[][] qIdx, List<Integer>[] qp) {
            boolean[][] reach = new boolean[n][n];
            final int INF = Integer.MAX_VALUE;
            for (int s = 0; s < n; s++) {
                int[] dist = new int[n];
                Arrays.fill(dist, INF);
                int[] parent = new int[n];
                Arrays.fill(parent, -1);
                dist[s] = 0;
                PriorityQueue<int[]> pq = new PriorityQueue<>(Comparator.comparingInt(x -> x[0]));
                pq.add(new int[]{0, s});
                while (!pq.isEmpty()) {
                    if (Thread.currentThread().isInterrupted()) return reach;
                    int[] cur = pq.poll();
                    int u = cur[1];
                    if (cur[0] > dist[u]) continue;
                    for (int v = 0; v < n; v++) {
                        if (!adj[u][v]) continue;
                        int nd = dist[u] + 1;
                        if (nd < dist[v]) {
                            dist[v] = nd;
                            parent[v] = u;
                            pq.add(new int[]{nd, v});
                        }
                    }
                }
                for (int t = 0; t < n; t++) {
                    if (dist[t] == INF) continue;
                    reach[s][t] = true;
                    if (qIdx[s][t] >= 0) qp[qIdx[s][t]] = pathFromParents(parent, s, t);
                }
            }
            return reach;
        }

        static List<Integer> pathFromParents(int[] parent, int s, int t) {
            LinkedList<Integer> p = new LinkedList<>();
            for (int cur = t; cur != -1; cur = parent[cur]) {
                p.addFirst(cur);
                if (cur == s) break;
            }
            return new ArrayList<>(p);
        }

        static String pathString(List<String> roles, List<Integer> path) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < path.size(); i++) {
                if (i > 0) sb.append(" -> ");
                sb.append(roles.get(path.get(i)));
            }
            return sb.toString();
        }

        static long countPairs(boolean[][] r) {
            long c = 0;
            for (int i = 0; i < r.length; i++)
                for (int j = 0; j < r.length; j++)
                    if (i != j && r[i][j]) c++;
            return c;
        }

        static void printMatrix(List<String> roles, boolean[][] r) {
            int n = roles.size();
            if (n > 20) { System.out.println("(matrix not printed: more than 20 roles)"); return; }
            System.out.print("     ");
            for (String s : roles) System.out.printf("%-3s", s);
            System.out.println();
            for (int i = 0; i < n; i++) {
                System.out.printf("%-5s", roles.get(i));
                for (int j = 0; j < n; j++) System.out.printf("%-3s", r[i][j] ? "1" : "0");
                System.out.println();
            }
        }

        static void printQueries(Graph g, int[][] queries, boolean[][] reach, List<Integer>[] qp) {
            System.out.println("\nQueries:");
            for (int q = 0; q < queries.length; q++) {
                int a = queries[q][0], b = queries[q][1];
                String name = g.roles.get(a) + " -> " + g.roles.get(b);
                if (!reach[a][b]) { System.out.println(name + ": NO"); continue; }
                List<Integer> w = qp[q];
                for (int p = 0; p < q && w == null; p++)
                    if (queries[p][0] == a && queries[p][1] == b) w = qp[p];
                System.out.println(name + ": YES  witness: " + (w == null ? "(not recorded)" : pathString(g.roles, w)));
            }
        }

        @SuppressWarnings("unchecked")
        static void run(String[] args) {
            try {
                if (args.length != 1) {
                    System.out.println("Usage: GreedyDijkstra <input.txt>");
                    return;
                }
                Graph g = parse(Paths.get(args[0]));
                int n = g.roles.size();
                boolean[][] adj = new boolean[n][n];
                for (int[] e : g.edges) adj[e[0]][e[1]] = true;

                int[][] queries = g.queries.toArray(new int[0][]);
                List<Integer>[] qp = new List[queries.length];
                int[][] qIdx = new int[n][n];
                for (int[] row : qIdx) Arrays.fill(row, -1);
                for (int q = 0; q < queries.length; q++) {
                    int a = queries[q][0], b = queries[q][1];
                    if (a == b) qp[q] = new ArrayList<>(List.of(a));
                    else if (qIdx[a][b] < 0) qIdx[a][b] = q;
                }

                ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r);
                    t.setDaemon(true);
                    return t;
                });
                long t0 = System.nanoTime();
                Future<boolean[][]> fut = pool.submit(() -> solve(adj, n, qIdx, qp));
                boolean[][] reach = null;
                try {
                    reach = fut.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
                } catch (TimeoutException e) {
                    fut.cancel(true);
                } catch (InterruptedException | ExecutionException e) {
                    System.err.println("Error while running algorithm: " + e);
                    return;
                } finally {
                    pool.shutdownNow();
                }
                long ms = (System.nanoTime() - t0) / 1_000_000;

                System.out.println("Algorithm: Greedy (repeated Dijkstra, unit edge costs)");
                System.out.println("Roles: " + n + ", directed edges: " + g.edges.size());
                if (reach == null) {
                    System.out.println("TIMEOUT: stopped after " + TIMEOUT_MINUTES + " minutes. No full result.");
                    return;
                }
                System.out.println("Execution time: " + ms + " ms");
                System.out.println("Objective value (reachable ordered pairs, i != j): " + countPairs(reach));
                System.out.println("\nReachability matrix:");
                printMatrix(g.roles, reach);
                printQueries(g, queries, reach, qp);
            } catch (NoSuchFileException e) {
                System.err.println("Error: file not found: " + e.getFile());
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Error: " + e.getMessage());
            }
        }
    }

    // =====================================================================
    // Method 3: Dynamic programming (Warshall's algorithm)
    // =====================================================================
    static class WarshallDP {

        static final int TIMEOUT_MINUTES = 5;

        static class Graph {
            final List<String> roles = new ArrayList<>();
            final Map<String, Integer> index = new HashMap<>();
            final List<int[]> edges = new ArrayList<>();
            final List<int[]> queries = new ArrayList<>();
        }

        static Graph parse(Path file) throws IOException {
            Graph g = new Graph();
            int expectedEdges = -1;
            List<String> lines = Files.readAllLines(file);
            for (int ln = 1; ln <= lines.size(); ln++) {
                String line = lines.get(ln - 1).trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                String key = t[0].toUpperCase();
                if (key.equals("ROLES")) {
                    for (int i = 1; i < t.length; i++) {
                        if (g.index.containsKey(t[i]))
                            throw new IllegalArgumentException("line " + ln + ": duplicate role '" + t[i] + "'");
                        g.index.put(t[i], g.roles.size());
                        g.roles.add(t[i]);
                    }
                } else if (key.equals("EDGES")) {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected 'EDGES <count>'");
                    expectedEdges = Integer.parseInt(t[1]);
                } else if (key.equals("QUERY")) {
                    if (t.length != 3) throw new IllegalArgumentException("line " + ln + ": expected 'QUERY <from> <to>'");
                    g.queries.add(new int[]{lookup(g, t[1], ln), lookup(g, t[2], ln)});
                } else {
                    if (t.length != 2) throw new IllegalArgumentException("line " + ln + ": expected edge 'u v', got: " + line);
                    g.edges.add(new int[]{lookup(g, t[0], ln), lookup(g, t[1], ln)});
                }
            }
            if (g.roles.isEmpty()) throw new IllegalArgumentException("no ROLES line found");
            if (expectedEdges >= 0 && expectedEdges != g.edges.size())
                throw new IllegalArgumentException("EDGES declares " + expectedEdges + " but found " + g.edges.size());
            return g;
        }

        static int lookup(Graph g, String name, int ln) {
            Integer i = g.index.get(name);
            if (i == null) throw new IllegalArgumentException("line " + ln + ": unknown role '" + name + "'");
            return i;
        }

        static boolean[][] solve(boolean[][] adj, int n, int[][] qIdx, List<Integer>[] qp) {
            boolean[][] r = new boolean[n][n];
            int[][] next = new int[n][n];
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) {
                    r[i][j] = adj[i][j] || i == j;
                    next[i][j] = (i == j) ? i : (adj[i][j] ? j : -1);
                }
            for (int k = 0; k < n; k++)
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++)
                        if (!r[i][j] && r[i][k] && r[k][j]) {
                            r[i][j] = true;
                            next[i][j] = next[i][k];
                        }
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (qIdx[i][j] >= 0 && r[i][j]) qp[qIdx[i][j]] = walk(next, i, j);
            return r;
        }

        static List<Integer> walk(int[][] next, int i, int j) {
            List<Integer> path = new ArrayList<>();
            path.add(i);
            int cur = i;
            while (cur != j) {
                cur = next[cur][j];
                path.add(cur);
            }
            return path;
        }

        static String pathString(List<String> roles, List<Integer> path) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < path.size(); i++) {
                if (i > 0) sb.append(" -> ");
                sb.append(roles.get(path.get(i)));
            }
            return sb.toString();
        }

        static long countPairs(boolean[][] r) {
            long c = 0;
            for (int i = 0; i < r.length; i++)
                for (int j = 0; j < r.length; j++)
                    if (i != j && r[i][j]) c++;
            return c;
        }

        static void printMatrix(List<String> roles, boolean[][] r) {
            int n = roles.size();
            if (n > 20) { System.out.println("(matrix not printed: more than 20 roles)"); return; }
            System.out.print("     ");
            for (String s : roles) System.out.printf("%-3s", s);
            System.out.println();
            for (int i = 0; i < n; i++) {
                System.out.printf("%-5s", roles.get(i));
                for (int j = 0; j < n; j++) System.out.printf("%-3s", r[i][j] ? "1" : "0");
                System.out.println();
            }
        }

        static void printQueries(Graph g, int[][] queries, boolean[][] reach, List<Integer>[] qp) {
            System.out.println("\nQueries:");
            for (int q = 0; q < queries.length; q++) {
                int a = queries[q][0], b = queries[q][1];
                String name = g.roles.get(a) + " -> " + g.roles.get(b);
                if (!reach[a][b]) { System.out.println(name + ": NO"); continue; }
                List<Integer> w = qp[q];
                for (int p = 0; p < q && w == null; p++)
                    if (queries[p][0] == a && queries[p][1] == b) w = qp[p];
                System.out.println(name + ": YES  witness: " + (w == null ? "(not recorded)" : pathString(g.roles, w)));
            }
        }

        @SuppressWarnings("unchecked")
        static void run(String[] args) {
            try {
                if (args.length != 1) {
                    System.out.println("Usage: WarshallDP <input.txt>");
                    return;
                }
                Graph g = parse(Paths.get(args[0]));
                int n = g.roles.size();
                boolean[][] adj = new boolean[n][n];
                for (int[] e : g.edges) adj[e[0]][e[1]] = true;

                int[][] queries = g.queries.toArray(new int[0][]);
                List<Integer>[] qp = new List[queries.length];
                int[][] qIdx = new int[n][n];
                for (int[] row : qIdx) Arrays.fill(row, -1);
                for (int q = 0; q < queries.length; q++) {
                    int a = queries[q][0], b = queries[q][1];
                    if (a == b) qp[q] = new ArrayList<>(List.of(a));
                    else if (qIdx[a][b] < 0) qIdx[a][b] = q;
                }

                ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r);
                    t.setDaemon(true);
                    return t;
                });
                long t0 = System.nanoTime();
                Future<boolean[][]> fut = pool.submit(() -> solve(adj, n, qIdx, qp));
                boolean[][] reach = null;
                try {
                    reach = fut.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
                } catch (TimeoutException e) {
                    fut.cancel(true);
                } catch (InterruptedException | ExecutionException e) {
                    System.err.println("Error while running algorithm: " + e);
                    return;
                } finally {
                    pool.shutdownNow();
                }
                long ms = (System.nanoTime() - t0) / 1_000_000;

                System.out.println("Algorithm: Dynamic Programming (Warshall)");
                System.out.println("Roles: " + n + ", directed edges: " + g.edges.size());
                if (reach == null) {
                    System.out.println("TIMEOUT: stopped after " + TIMEOUT_MINUTES + " minutes. No full result.");
                    return;
                }
                System.out.println("Execution time: " + ms + " ms");
                System.out.println("Objective value (reachable ordered pairs, i != j): " + countPairs(reach));
                System.out.println("\nReachability matrix:");
                printMatrix(g.roles, reach);
                printQueries(g, queries, reach, qp);
            } catch (NoSuchFileException e) {
                System.err.println("Error: file not found: " + e.getFile());
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Error: " + e.getMessage());
            }
        }
    }
}
