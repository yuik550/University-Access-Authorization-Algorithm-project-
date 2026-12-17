import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class BruteForce {

    static final int TIMEOUT_MINUTES = 5;

    static class Graph {
        final List<String> roles = new ArrayList<>();
        final Map<String, Integer> index = new HashMap<>();
        final List<int[]> edges = new ArrayList<>();
        final List<int[]> queries = new ArrayList<>();
    }

    // ---------- Input parsing and validation ----------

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

    // ---------- Algorithm ----------

    static boolean[][] solve(boolean[][] adj, int n, int[][] qIdx, List<Integer>[] qp) {
        boolean[][] reach = new boolean[n][n];
        for (int s = 0; s < n; s++) {
            boolean[] onPath = new boolean[n];
            Deque<Integer> path = new ArrayDeque<>();
            path.addLast(s);
            onPath[s] = true;
            dfs(s, s, adj, n, onPath, path, reach, qIdx, qp);
            reach[s][s] = true; // diagonal is true by definition
        }
        return reach;
    }

    static void dfs(int s, int u, boolean[][] adj, int n, boolean[] onPath, Deque<Integer> path,
                    boolean[][] reach, int[][] qIdx, List<Integer>[] qp) {
        if (Thread.currentThread().isInterrupted()) return; // stops after timeout
        for (int v = 0; v < n; v++) {
            if (!adj[u][v] || onPath[v]) continue; // simple paths only
            path.addLast(v);
            if (!reach[s][v]) {
                reach[s][v] = true;
                if (qIdx[s][v] >= 0) qp[qIdx[s][v]] = new ArrayList<>(path); // first path found
            }
            onPath[v] = true;
            dfs(s, v, adj, n, onPath, path, reach, qIdx, qp);
            onPath[v] = false;
            path.removeLast();
        }
    }

    // ---------- Reporting ----------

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

    // ---------- Entry point ----------

    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        try {
            if (args.length != 1) {
                System.out.println("Usage: java BruteForce <input.txt>");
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
                if (a == b) qp[q] = new ArrayList<>(List.of(a));      // trivial witness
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
                System.exit(1);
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
            System.exit(1);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }
}
