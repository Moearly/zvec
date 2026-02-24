package com.example.zvecdemo;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import org.zvec.Collection;
import org.zvec.SearchResult;
import org.zvec.ZvecException;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Zvec 向量数据库 Android 严格验证测试
 *
 * 测试分 3 大类：
 * A. 核心 API 完整性测试 (CRUD + 生命周期)
 * B. 向量相似度数学正确性验证
 * C. 向量数据库特性测试 (持久化、删除生效、大批量、性能)
 */
public class ZvecTestActivity extends AppCompatActivity {

    private static final String TAG = "ZvecTest";
    private static final int DIM = 128;

    private TextView tvLog;
    private ScrollView scrollView;
    private StringBuilder logBuilder = new StringBuilder();
    private Handler mainHandler = new Handler(Looper.getMainLooper());

    private int passCount = 0;
    private int failCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        scrollView = new ScrollView(this);
        tvLog = new TextView(this);
        tvLog.setPadding(32, 48, 32, 32);
        tvLog.setTextSize(13);
        tvLog.setTypeface(android.graphics.Typeface.MONOSPACE);
        tvLog.setTextColor(0xFFE0E0E0);
        scrollView.setBackgroundColor(0xFF1E1E1E);
        scrollView.addView(tvLog);
        setContentView(scrollView);

        log("╔════════════════════════════════════════╗");
        log("║  Zvec Android 严格验证测试 v2.0       ║");
        log("╚════════════════════════════════════════╝\n");

        new Thread(() -> {
            try {
                testA_CoreAPI();
                testB_VectorMath();
                testC_Features();
            } catch (Exception e) {
                log("\n💥 未捕获异常: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                Log.e(TAG, "Uncaught", e);
            }
            log("\n╔════════════════════════════════════════╗");
            log("║  测试结果: " + passCount + " 通过, " + failCount + " 失败");
            log("║  " + (failCount == 0 ? "🎉 全部通过!" : "❌ 有失败项!"));
            log("╚════════════════════════════════════════╝");
        }).start();
    }

    // ================================================================
    // A. 核心 API 完整性测试
    // ================================================================
    private void testA_CoreAPI() {
        log("\n━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        log("  A. 核心 API 完整性测试");
        log("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        String dbPath = dbPath("test_api");
        deleteDir(new File(dbPath));

        // A1: createAndOpen
        log("\n[A1] createAndOpen - 创建新 Collection");
        Collection col = null;
        try {
            col = Collection.createAndOpen(dbPath, "api_test", "vec", DIM);
            assertTrue("createAndOpen 返回非 null", col != null);
            assertTrue("Collection 未关闭", !col.isClosed());
            log("  路径: " + col.getPath());
        } catch (ZvecException e) {
            fail("createAndOpen 抛异常: " + e.getMessage());
            return;
        }

        // A2: insert 单条
        log("\n[A2] insert - 插入单条向量");
        try {
            float[] v = makeVector(1.0f, 0.0f); // 第一维为1, 其余为0 (归一化)
            col.insert("single_001", v);
            pass("insert 单条成功");
        } catch (ZvecException e) {
            fail("insert 抛异常: " + e.getMessage());
        }

        // A3: insert 批量
        log("\n[A3] insertBatch - 批量插入");
        try {
            for (int i = 0; i < 20; i++) {
                float[] v = randomNormalizedVector(new Random(i));
                col.insert("batch_" + String.format("%03d", i), v);
            }
            pass("批量插入 20 条成功");
        } catch (ZvecException e) {
            fail("批量插入抛异常: " + e.getMessage());
        }

        // A4: flush
        log("\n[A4] flush - 刷新到磁盘");
        try {
            col.flush();
            pass("flush 成功");
        } catch (ZvecException e) {
            fail("flush 抛异常: " + e.getMessage());
        }

        // A5: optimize
        log("\n[A5] optimize - 构建索引");
        try {
            col.optimize();
            pass("optimize 成功");
        } catch (ZvecException e) {
            fail("optimize 抛异常: " + e.getMessage());
        }

        // A6: query
        log("\n[A6] query - 向量查询");
        try {
            float[] q = makeVector(1.0f, 0.0f);
            List<SearchResult> results = col.query(q, 5);
            assertTrue("query 返回非 null", results != null);
            assertTrue("query 返回 > 0 结果", results.size() > 0);
            log("  返回 " + results.size() + " 条结果");
            for (SearchResult r : results) {
                log("    " + r.getId() + " → score=" + String.format("%.6f", r.getScore()));
            }
        } catch (ZvecException e) {
            fail("query 抛异常: " + e.getMessage());
        }

        // A7: delete
        log("\n[A7] delete - 删除文档");
        try {
            col.delete("batch_005");
            pass("delete batch_005 成功");
        } catch (ZvecException e) {
            fail("delete 抛异常: " + e.getMessage());
        }

        // A8: close
        log("\n[A8] close - 关闭 Collection");
        col.close();
        assertTrue("close 后 isClosed()=true", col.isClosed());

        // A9: open - 重新打开已有的
        log("\n[A9] open - 重新打开已有 Collection");
        try {
            Collection reopened = Collection.open(dbPath, "vec");
            assertTrue("reopen 不为 null", reopened != null);
            List<SearchResult> r2 = reopened.query(makeVector(1.0f, 0.0f), 3);
            assertTrue("reopen 后 query 有结果", r2 != null && r2.size() > 0);
            reopened.close();
            pass("open + query + close 成功");
        } catch (ZvecException e) {
            fail("open 抛异常: " + e.getMessage());
        }

        // A10: 参数校验
        log("\n[A10] 参数校验 - 非法参数应抛异常");
        try {
            Collection.createAndOpen("", "", "", 0);
            fail("空路径应抛 IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            pass("空路径正确抛出 IllegalArgumentException");
        } catch (ZvecException e) {
            pass("空路径抛出 ZvecException (可接受)");
        }

        // A11: close 后操作应抛异常
        log("\n[A11] close 后操作应抛异常");
        try {
            col.insert("after_close", new float[DIM]);
            fail("close 后 insert 应抛 IllegalStateException");
        } catch (IllegalStateException e) {
            pass("close 后 insert 正确抛出 IllegalStateException");
        } catch (ZvecException e) {
            pass("close 后 insert 抛异常 (可接受)");
        }

        deleteDir(new File(dbPath));
    }

    // ================================================================
    // B. 向量相似度数学正确性验证
    // ================================================================
    private void testB_VectorMath() {
        log("\n━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        log("  B. 向量相似度数学正确性验证");
        log("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        String dbPath = dbPath("test_math");
        deleteDir(new File(dbPath));

        try {
            Collection col = Collection.createAndOpen(dbPath, "math_test", "vec", DIM);

            // 构造 4 类已知向量
            float[] vA = makeVector(1.0f, 0.0f);    // [1,0,0,...] 单位向量 A方向
            float[] vB = makeVector(0.0f, 1.0f);    // [0,1,0,...] 正交方向 B
            float[] vSimilar = makeVector(0.9f, 0.1f); // 与 A 相似
            float[] vOpposite = makeVector(-1.0f, 0.0f); // A 的反方向

            col.insert("vec_A", vA);
            col.insert("vec_B", vB);
            col.insert("vec_similar", vSimilar);
            col.insert("vec_opposite", vOpposite);

            // 插入一些随机噪声向量
            Random rand = new Random(99);
            for (int i = 0; i < 50; i++) {
                col.insert("noise_" + i, randomNormalizedVector(rand));
            }

            col.flush();
            col.optimize();

            // B1: 自查询 - 同方向向量应该得分最高且接近 1.0
            log("\n[B1] 自查询 - 同向量 InnerProduct 应 ≈ 1.0");
            List<SearchResult> r1 = col.query(vA, 10);
            printResults(r1);
            SearchResult topResult = r1.get(0);
            assertTrue("自查询 Top1 是 vec_A", "vec_A".equals(topResult.getId()));
            assertTrue("自查询分数 ≈ 1.0 (实际: " + topResult.getScore() + ")",
                    Math.abs(topResult.getScore() - 1.0f) < 0.01f);

            // B2: 相似向量应排在随机噪声之前
            log("\n[B2] 相似向量排序验证");
            float scoreSimilar = findScore(r1, "vec_similar");
            float scoreB = findScore(r1, "vec_B");
            float scoreOpp = findScore(r1, "vec_opposite");
            log("  vec_similar score = " + String.format("%.6f", scoreSimilar));
            log("  vec_B score       = " + String.format("%.6f", scoreB));
            log("  vec_opposite score= " + String.format("%.6f", scoreOpp));
            assertTrue("相似向量 > 正交向量 (" + scoreSimilar + " > " + scoreB + ")",
                    scoreSimilar > scoreB);

            // B3: InnerProduct 数学验证
            // IP(vA, vSimilar) = 1*0.9/norm + 0*0.1/norm ≈ 0.9/sqrt(0.81+0.01) ≈ 0.9/0.906 ≈ 0.993
            log("\n[B3] InnerProduct 数学验证");
            float expectedIP = dotProduct(vA, vSimilar);
            log("  手算 IP(A, similar) = " + String.format("%.6f", expectedIP));
            log("  Zvec 返回 score     = " + String.format("%.6f", scoreSimilar));
            assertTrue("IP 数学偏差 < 0.05",
                    Math.abs(scoreSimilar - expectedIP) < 0.05f);

            // B4: 正交向量 IP ≈ 0
            log("\n[B4] 正交向量 InnerProduct ≈ 0");
            float expectedIPB = dotProduct(vA, vB);
            log("  手算 IP(A, B) = " + String.format("%.6f", expectedIPB));
            log("  Zvec score    = " + String.format("%.6f", scoreB));
            assertTrue("正交向量 IP 接近 0 (|score| < 0.1)",
                    Math.abs(scoreB) < 0.1f);

            // B5: 反向向量 IP ≈ -1
            log("\n[B5] 反向向量 InnerProduct ≈ -1");
            float expectedIPOpp = dotProduct(vA, vOpposite);
            log("  手算 IP(A, Opp) = " + String.format("%.6f", expectedIPOpp));
            log("  Zvec score      = " + String.format("%.6f", scoreOpp));
            assertTrue("反向向量 IP 接近 -1 (score < -0.9)",
                    scoreOpp < -0.9f);

            // B6: 用 B 方向查询, vec_B 应排第一
            log("\n[B6] 不同方向查询, vec_B 应排第一");
            List<SearchResult> r2 = col.query(vB, 5);
            printResults(r2);
            assertTrue("用 B 查询 Top1 是 vec_B", "vec_B".equals(r2.get(0).getId()));
            assertTrue("用 B 查 vec_B score ≈ 1.0",
                    Math.abs(r2.get(0).getScore() - 1.0f) < 0.01f);

            col.close();
            deleteDir(new File(dbPath));

        } catch (ZvecException e) {
            fail("B 测试异常: " + e.getMessage());
            Log.e(TAG, "Math test error", e);
        }
    }

    // ================================================================
    // C. 向量数据库特性测试
    // ================================================================
    private void testC_Features() {
        log("\n━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        log("  C. 向量数据库特性测试");
        log("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        // C1: 删除后真正消失
        log("\n[C1] 删除验证 - 删除后不再出现在查询结果中");
        String dbPath1 = dbPath("test_delete");
        deleteDir(new File(dbPath1));
        try {
            Collection col = Collection.createAndOpen(dbPath1, "del_test", "vec", DIM);
            float[] v1 = makeVector(1.0f, 0.0f);
            float[] v2 = makeVector(0.9f, 0.1f);
            float[] v3 = makeVector(0.8f, 0.2f);
            col.insert("keep_1", v1);
            col.insert("to_delete", v2);
            col.insert("keep_2", v3);
            col.flush();
            col.optimize();

            // 删除前查询
            List<SearchResult> before = col.query(v1, 10);
            boolean foundBefore = findScore(before, "to_delete") > -999f;
            log("  删除前 to_delete 在结果中: " + foundBefore);

            // 执行删除
            col.delete("to_delete");
            col.flush();
            col.optimize();

            // 删除后查询
            List<SearchResult> after = col.query(v1, 10);
            boolean foundAfter = false;
            for (SearchResult r : after) {
                if ("to_delete".equals(r.getId())) {
                    foundAfter = true;
                    break;
                }
            }
            log("  删除后 to_delete 在结果中: " + foundAfter);
            assertTrue("删除前 to_delete 存在", foundBefore);
            assertTrue("删除后 to_delete 已消失", !foundAfter);
            col.close();
            deleteDir(new File(dbPath1));
        } catch (ZvecException e) {
            fail("C1 异常: " + e.getMessage());
        }

        // C2: 持久化验证 - 写入→关闭→重开→数据还在
        log("\n[C2] 持久化验证 - 数据跨 Session 存活");
        String dbPath2 = dbPath("test_persist");
        deleteDir(new File(dbPath2));
        float[] persistVec = makeVector(0.7f, 0.3f);
        try {
            // Session 1: 写入
            Collection col1 = Collection.createAndOpen(dbPath2, "persist", "vec", DIM);
            col1.insert("persist_doc", persistVec);
            col1.flush();
            col1.optimize();
            col1.close();
            log("  Session 1: 写入 persist_doc 并关闭");

            // Session 2: 重新打开查询
            Collection col2 = Collection.open(dbPath2, "vec");
            List<SearchResult> results = col2.query(persistVec, 5);
            boolean found = false;
            float score = -999f;
            for (SearchResult r : results) {
                if ("persist_doc".equals(r.getId())) {
                    found = true;
                    score = r.getScore();
                    break;
                }
            }
            log("  Session 2: persist_doc 存在=" + found + ", score=" + String.format("%.4f", score));
            assertTrue("持久化后数据存在", found);
            assertTrue("持久化后 score ≈ 1.0", Math.abs(score - 1.0f) < 0.01f);
            col2.close();
            deleteDir(new File(dbPath2));
        } catch (ZvecException e) {
            fail("C2 异常: " + e.getMessage());
        }

        // C3: 大批量插入+查询性能
        log("\n[C3] 大批量性能测试 - 1000 条向量");
        String dbPath3 = dbPath("test_perf");
        deleteDir(new File(dbPath3));
        try {
            Collection col = Collection.createAndOpen(dbPath3, "perf", "vec", DIM);
            Random rand = new Random(42);
            float[][] vecs = new float[1000][DIM];

            // 插入
            long t0 = System.currentTimeMillis();
            for (int i = 0; i < 1000; i++) {
                vecs[i] = randomNormalizedVector(rand);
                col.insert("p_" + i, vecs[i]);
            }
            long insertMs = System.currentTimeMillis() - t0;
            log("  插入 1000 条: " + insertMs + "ms (" +
                    String.format("%.0f", 1000.0 * 1000 / insertMs) + " vec/s)");

            // Flush
            t0 = System.currentTimeMillis();
            col.flush();
            long flushMs = System.currentTimeMillis() - t0;
            log("  flush: " + flushMs + "ms");

            // Optimize
            t0 = System.currentTimeMillis();
            col.optimize();
            long optMs = System.currentTimeMillis() - t0;
            log("  optimize (建索引): " + optMs + "ms");

            // 查询 10 次取平均
            long totalQueryMs = 0;
            for (int i = 0; i < 10; i++) {
                t0 = System.currentTimeMillis();
                col.query(vecs[i], 10);
                totalQueryMs += System.currentTimeMillis() - t0;
            }
            float avgQueryMs = totalQueryMs / 10.0f;
            log("  查询平均耗时 (Top-10): " + String.format("%.1f", avgQueryMs) + "ms");

            pass("大批量测试完成");

            // C4: TopK 边界 - 请求超过实际文档数
            log("\n[C4] TopK 边界 - 请求 topk=5000 但只有 1000 条");
            List<SearchResult> bigK = col.query(vecs[0], 5000);
            log("  请求 5000, 实际返回: " + bigK.size());
            assertTrue("返回数 <= 1000", bigK.size() <= 1000);
            assertTrue("返回数 > 0", bigK.size() > 0);

            // C5: 查询结果有序性验证
            log("\n[C5] 结果有序性 - score 应递减");
            List<SearchResult> ordered = col.query(vecs[0], 20);
            boolean isOrdered = true;
            for (int i = 1; i < ordered.size(); i++) {
                if (ordered.get(i).getScore() > ordered.get(i - 1).getScore()) {
                    isOrdered = false;
                    log("  ❌ 无序: [" + (i - 1) + "]=" + ordered.get(i - 1).getScore()
                            + " < [" + i + "]=" + ordered.get(i).getScore());
                    break;
                }
            }
            assertTrue("查询结果按 score 递减排序", isOrdered);

            // C6: 自查询 Score=1.0 验证 (批量)
            log("\n[C6] 批量自查询验证 - 每个向量查自己应 score ≈ 1.0");
            int selfMatchCount = 0;
            int selfTop1Count = 0;
            for (int i = 0; i < 50; i++) {
                List<SearchResult> sr = col.query(vecs[i], 1);
                if (sr.size() > 0 && sr.get(0).getId().equals("p_" + i)) {
                    selfTop1Count++;
                }
                for (SearchResult r : col.query(vecs[i], 10)) {
                    if (r.getId().equals("p_" + i) && Math.abs(r.getScore() - 1.0f) < 0.01f) {
                        selfMatchCount++;
                        break;
                    }
                }
            }
            log("  50 次自查询 Top1 命中: " + selfTop1Count + "/50");
            log("  50 次自查询 Top10 内 score≈1.0 命中: " + selfMatchCount + "/50");
            assertTrue("自查询 Top1 命中率 > 90%", selfTop1Count >= 45);
            assertTrue("自查询 score≈1.0 命中率 > 90%", selfMatchCount >= 45);

            col.close();
            deleteDir(new File(dbPath3));
        } catch (ZvecException e) {
            fail("C3-C6 异常: " + e.getMessage());
            Log.e(TAG, "Perf test error", e);
        }
    }

    // ================================================================
    // 工具方法
    // ================================================================

    /** 创建特定方向的归一化向量: dim0=a, dim1=b, 其余=0, 然后归一化 */
    private float[] makeVector(float a, float b) {
        float[] v = new float[DIM];
        v[0] = a;
        if (DIM > 1) v[1] = b;
        float norm = (float) Math.sqrt(a * a + b * b);
        if (norm > 0) {
            for (int i = 0; i < DIM; i++) v[i] /= norm;
        }
        return v;
    }

    /** 生成随机归一化向量 */
    private float[] randomNormalizedVector(Random rand) {
        float[] v = new float[DIM];
        float norm = 0;
        for (int i = 0; i < DIM; i++) {
            v[i] = rand.nextFloat() - 0.5f;
            norm += v[i] * v[i];
        }
        norm = (float) Math.sqrt(norm);
        for (int i = 0; i < DIM; i++) v[i] /= norm;
        return v;
    }

    /** 手算两个向量的内积 */
    private float dotProduct(float[] a, float[] b) {
        float sum = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    /** 在结果中查找指定 ID 的 score, 找不到返回 -999 */
    private float findScore(List<SearchResult> results, String id) {
        for (SearchResult r : results) {
            if (id.equals(r.getId())) return r.getScore();
        }
        return -999f;
    }

    private void printResults(List<SearchResult> results) {
        for (int i = 0; i < results.size(); i++) {
            SearchResult r = results.get(i);
            log("  [" + i + "] " + r.getId() + " → " + String.format("%.6f", r.getScore()));
        }
    }

    private String dbPath(String name) {
        return new File(getFilesDir(), name).getAbsolutePath();
    }

    // ================================================================
    // 断言和日志
    // ================================================================

    private void assertTrue(String desc, boolean condition) {
        if (condition) {
            pass(desc);
        } else {
            fail(desc);
        }
    }

    private void pass(String msg) {
        passCount++;
        log("  ✅ PASS: " + msg);
    }

    private void fail(String msg) {
        failCount++;
        log("  ❌ FAIL: " + msg);
    }

    private void log(String msg) {
        Log.i(TAG, msg);
        logBuilder.append(msg).append("\n");
        mainHandler.post(() -> {
            tvLog.setText(logBuilder.toString());
            scrollView.fullScroll(ScrollView.FOCUS_DOWN);
        });
    }

    private void deleteDir(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteDir(child);
            }
        }
        file.delete();
    }
}
