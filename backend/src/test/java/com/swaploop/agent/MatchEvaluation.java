package com.swaploop.agent;

import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;

/** Offline, reproducible batch comparison. Does not connect to the application database. */
public final class MatchEvaluation {
    private static final int WARMUP = 3, RUNS = 7;
    private static final long SEED = 20261223L;
    private static final CycleMatcher MATCHER = new CycleMatcher();

    record Result(int pairs, int triples, int covered) {}
    record Sample(Result result, double milliseconds) {}

    static List<Offer> generate(int size) {
        var random = new Random(SEED);
        var items = new ArrayList<Offer>();
        for (int i = 1; i <= size; i++) {
            long category = random.nextInt(3) + 1;
            long wish = (category - 1 + (random.nextBoolean() ? 1 : 2)) % 3 + 1;
            items.add(new Offer(i, 1 + random.nextInt(60), category, 5000 + random.nextInt(15001),
                    Set.of(wish), Instant.EPOCH.plusSeconds(i), 1));
        }
        return List.copyOf(items);
    }

    static Result run(List<Offer> items, boolean three) {
        var pool = new ArrayList<>(items);
        var covered = new HashSet<Long>();
        int pairs = 0, triples = 0;
        while (true) {
            var best = MATCHER.best(pool, Set.of(), three);
            if (best.isEmpty()) break;
            var group = best.get();
            if (group.size() == 2) pairs++;
            else if (three && group.size() == 3) triples++;
            else throw new IllegalStateException("Unexpected group size");
            for (Offer item : group) {
                if (!covered.add(item.id())) throw new IllegalStateException("Duplicate item");
            }
            pool.removeAll(group);
        }
        return new Result(pairs, triples, covered.size());
    }

    private static Sample[] measure(List<Offer> items) {
        var expected = new Result[2];
        long[][] nanos = new long[2][RUNS];
        for (int i = -WARMUP; i < RUNS; i++) {
            for (int j = 0; j < 2; j++) {
                int mode = (i + j) & 1;
                long start = System.nanoTime();
                var result = run(items, mode == 1);
                if (i >= 0) nanos[mode][i] = System.nanoTime() - start;
                if (expected[mode] == null) expected[mode] = result;
                if (!expected[mode].equals(result)) throw new IllegalStateException("Unstable results");
            }
        }
        var samples = new Sample[2];
        for (int mode = 0; mode < 2; mode++) {
            Arrays.sort(nanos[mode]);
            samples[mode] = new Sample(expected[mode], nanos[mode][RUNS / 2] / 1e6);
        }
        return samples;
    }

    private static void print(int n, String mode, Sample sample) {
        var r = sample.result();
        System.out.printf(Locale.ROOT, "| %d | %s | %d | %d | %d | %.2f%% | %.3f |%n",
                n, mode, r.pairs(), r.triples(), r.covered(), 100.0 * r.covered() / n, sample.milliseconds());
    }

    public static void main(String[] args) throws Exception {
        var report = Path.of("target/surefire-reports/TEST-com.swaploop.agent.CycleMatcherTest.xml");
        var xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(report.toFile()).getDocumentElement();
        int total = Integer.parseInt(xml.getAttribute("tests"));
        int passed = total;
        for (String attr : List.of("failures","errors","skipped")) passed -= Integer.parseInt(xml.getAttribute(attr));
        if (total == 0 || passed != total) throw new IllegalStateException("Rule tests incomplete");
        System.out.println("# F10 双人和三人匹配效果评估\n");
        System.out.println("使用固定种子 " + SEED + " 生成 300 条模拟发布记录。各组取前 N 条，两个模式从同一份在架列表开始，按相同顺序输入。");
        System.out.println("物主从 60 个账号中随机选取，三类物品等概率，每件随机希望收到另一类，估值为 5000 至 20000 分。\n");
        System.out.println("| 样本量 | 模式 | 双人组 | 三人组 | 去重物品数 | 获方案覆盖率 | 中位耗时（毫秒） |");
        System.out.println("| ---: | --- | ---: | ---: | ---: | ---: | ---: |");
        var all = generate(300);
        var notes = new ArrayList<String>();
        for (int n : List.of(30,100,300)) {
            var items = all.subList(0, n);
            var samples = measure(items);
            var pairs = samples[0];
            var both = samples[1];
            print(n, "仅双人", pairs);
            print(n, "双人优先，允许三人", both);
            int extra = both.result().covered() - pairs.result().covered();
            notes.add(String.format(Locale.ROOT, "- %d 件样本中，开放三人交换多覆盖 %d 件，覆盖率变化 %+.2f 个百分点。",
                    n, extra, 100.0 * extra / n));
        }
        System.out.println("\n## 结果解读\n");
        notes.forEach(System.out::println);
        System.out.println("\n获方案覆盖率为进入方案的不同物品数除以初始在架物品数。成组后移出候选池，直到无解。待确认方案不计为成交。结果仅代表该模拟样本。");
        System.out.println("\n## 测试方法\n");
        System.out.printf(Locale.ROOT, "CycleMatcherTest 规则测试通过 %d/%d（%.1f%%），覆盖价差、物主、双人优先、排序、三人方向和旧组合排除。%n",
                passed, total, 100.0 * passed / total);
        System.out.println("\n两种模式逐轮交换运行顺序，每种规模和模式各预热 " + WARMUP + " 次，重复 " + RUNS + " 次取中位数。耗时包含复制候选、查找和移除成组物品，不含数据生成、数据库和 HTTP。计时受 JVM 预热和系统负载影响。");
        String cpu = Files.readAllLines(Path.of("/proc/cpuinfo")).stream().filter(s -> s.startsWith("model name"))
                .findFirst().map(s -> s.substring(s.indexOf(':') + 1).strip()).orElse(System.getProperty("os.arch"));
        System.out.println("\n运行环境为 Docker Linux，" + cpu + "，JDK " + System.getProperty("java.version")
                + "，JVM 可用处理器数 " + Runtime.getRuntime().availableProcessors() + "，最大堆 512 MiB。");
        System.out.println("\n在仓库根目录用 PowerShell 7 运行 `./backend/evaluate.ps1` 可重新生成报告。");
    }
}
