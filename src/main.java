import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class Main {

    static final int TIMEOUT_MINUTES = 5;

    static final String[] NAMES = {
        "", "Brute Force (simple path enumeration)",
        "Greedy (repeated Dijkstra, unit costs)",
        "Dynamic Programming (Warshall)"
    };

    static class Result {
        String name;
        boolean[][] reach;      // null if the run timed out
        List<Integer>[] qp;     // witness paths for the queries
        long ms;
    }

    public static void main(String[] args) {
        try {
            if (args.length != 1) {
                System.out.println("Usage: java Main <input.txt>");
                return;
            }
            BruteForce.Graph g = BruteForce.parse(Paths.get(args[0]));
            int n = g.roles.size();
            boolean[][] adj = new boolean[n][n];
            for (int[] e : g.edges) adj[e[0]][e[1]] = true;
            int[][] queries = g.queries.toArray(new int[0][]);

            int choice = askChoice();
            System.out.println("Roles: " + n + ", directed edges: " + g.edges.size());

            if (choice == 4) {
                List<Result> results = new ArrayList<>();
                for (int m = 1; m <= 3; m++) {
                    System.out.println("\n========== " + NAMES[m] + " ==========");
                    Result r = runOne(m, g, adj, n, queries);
                    printResult(g, queries, r);
                    results.add(r);
                }
                printComparison(results);
            } else {
                System.out.println("\n========== " + NAMES[choice] + " ==========");
                Result r = runOne(choice, g, adj, n, queries);
                printResult(g, queries, r);
            }
        } catch (NoSuchFileException e) {
            System.err.println("Error: file not found: " + e.getFile());
            System.exit(1);
        } catch (IllegalArgumentException | java.io.IOException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Unexpected error: " + e);
            System.exit(1);
        }
    }

    // Asks the user until they enter 1, 2, 3 or 4.
    static int askChoice() {
        Scanner in = new Scanner(System.in);
        while (true) {
            System.out.println("Which algorithm do you want to run?");
            System.out.println("  1) Brute Force");
            System.out.println("  2) Greedy (repeated Dijkstra)");
            System.out.println("  3) Dynamic Programming (Warshall)");
            System.out.println("  4) All three, one after another, with a comparison");
            System.out.print("Enter 1, 2, 3 or 4: ");
            if (!in.hasNextLine()) System.exit(0);
            String s = in.nextLine().trim();
            if (s.matches("[1-4]")) return Integer.parseInt(s);
            System.out.println("Please enter 1, 2, 3 or 4.\n");
        }
    }

    // Runs one algorithm in a background thread, with the 5-minute limit.
    @SuppressWarnings("unchecked")
    static Result runOne(int which, BruteForce.Graph g, boolean[][] adj, int n, int[][] queries) throws Exception {
        int[][] qIdx = new int[n][n];
        for (int[] row : qIdx) Arrays.fill(row, -1);
        List<Integer>[] qp = new List[queries.length];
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
        Result res = new Result();
        res.name = NAMES[which];
        res.qp = qp;
        long t0 = System.nanoTime();
        Future<boolean[][]> fut = pool.submit(() -> {
            switch (which) {
                case 1:  return BruteForce.solve(adj, n, qIdx, qp);
                case 2:  return GreedyDijkstra.solve(adj, n, qIdx, qp);
                default: return WarshallDP.solve(adj, n, qIdx, qp);
            }
        });
        try {
            res.reach = fut.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
        } catch (TimeoutException e) {
            fut.cancel(true);
            res.reach = null;
        } finally {
            pool.shutdownNow();
            res.ms = (System.nanoTime() - t0) / 1_000_000;
        }
        return res;
    }

    static void printResult(BruteForce.Graph g, int[][] queries, Result r) {
        System.out.println("Algorithm: " + r.name);
        if (r.reach == null) {
            System.out.println("TIMEOUT: stopped after " + TIMEOUT_MINUTES + " minutes. No full result.");
            return;
        }
        System.out.println("Execution time: " + r.ms + " ms");
        System.out.println("Objective value (reachable ordered pairs, i != j): " + BruteForce.countPairs(r.reach));
        System.out.println("\nReachability matrix:");
        BruteForce.printMatrix(g.roles, r.reach);
        BruteForce.printQueries(g, queries, r.reach, r.qp);
    }

    // Compares the finished runs: same matrix, same objective value, and a table of times.
    static void printComparison(List<Result> results) {
        System.out.println("\n========== Comparison ==========");
        System.out.printf("%-42s %-12s %-12s%n", "Algorithm", "Time (ms)", "Objective");
        boolean[][] base = null;
        boolean allSame = true;
        for (Result r : results) {
            if (r.reach == null) {
                System.out.printf("%-42s %-12s %-12s%n", r.name, "TIMEOUT", "-");
                allSame = false;
                continue;
            }
            System.out.printf("%-42s %-12d %-12d%n", r.name, r.ms, BruteForce.countPairs(r.reach));
            if (base == null) base = r.reach;
            else if (!Arrays.deepEquals(base, r.reach)) allSame = false;
        }
        if (base == null) {
            System.out.println("\nNo algorithm finished, so there is nothing to compare.");
        } else if (allSame && results.stream().allMatch(r -> r.reach != null)) {
            System.out.println("\nAll three produced the same reachability matrix.");
        } else {
            System.out.println("\nSome runs timed out or produced different matrices.");
        }
    }
}
