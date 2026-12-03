package com.princess.ghfetch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.princess.ghfetch.ui.Anim;
import com.princess.ghfetch.ui.ChipBar;
import com.princess.ghfetch.ui.FlowBackground;
import com.princess.ghfetch.ui.GlassCard;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 主界面。
 *
 * 三个入口合成一条线：
 *  1. 上方一句话输入 → IntentParser 拆词与细分 → 联网抓，不用自己挑分类；
 *  2. 抓完立刻按场景与档位过滤，只留跟自己有关；
 *  3. 列表一行给足信息，点进详情看中文说明，左推隐藏不感兴趣的。
 */
public class MainActivity extends Activity {

    /** 顶部视图模式：全部 / 只看收藏 */
    private static final int VIEW_ALL = 0;
    private static final int VIEW_FAV = 1;
    private static final int VIEW_CN = 2;

    private Prefs prefs;
    private Theme theme;
    private DbHelper db;

    private FlowBackground background;
    private FrameLayout root;
    private ListView list;
    private RepoAdapter adapter;
    private ChipBar groupBar, catBar, modeBar;
    private EditText search;
    private TextView countLabel, emptyLabel, modeTag, hiddenBtn, echoLabel;
    private View emptyHolder;
    private ProgressBar fetchBar;
    private TextView fetchText;
    private GlassCard fetchPanel;

    private String curGroup = "";
    private String curCat = "";
    private String curQuery = "";
    private int viewMode = VIEW_ALL;
    private boolean fetching = false;

    /** AI 搜正在跑，防连点重入 */
    private boolean searching = false;
    /** 搜索框防抖：中文输入法组合态下每个字母都会回调，不能直接查库 */
    private final android.os.Handler searchHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable searchReload = () -> reload();
    /** 标签条只在数据变化时重建，避免点击后整条闪一下 */
    private String lastGroupsKey = null;
    private String lastCatsKey = null;
    private TextView btnNet;
    private TextView btnLink;

    private final BroadcastReceiver doneReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            stopFetchUi();
            reload();
            String err = i.getStringExtra("error");
            int n = i.getIntExtra("collected", 0);
            Toast.makeText(MainActivity.this,
                    err == null ? ("抓取完成，收录 " + n + " 条") : ("抓取结束：" + err),
                    Toast.LENGTH_LONG).show();
        }
    };

    @Override
    protected void onCreate(Bundle st) {
        super.onCreate(st);
        DbHelper.seedIfNeeded(this);
        prefs = new Prefs(this);
        theme = new Theme(this, prefs);
        db = new DbHelper(this);

        Theme.fullscreen(this);
        buildUi();
        reload();
        // 首次进来用本地规则把可用性补一遍，零额度
        new Thread(() -> {
            try {
                new Fetcher(db, prefs).refreshAvailability();
            } catch (Exception ignored) {
            }
        }, "avail-init").start();

        IntentFilter f = new IntentFilter(FetchService.ACTION_DONE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(doneReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(doneReceiver, f);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Theme newTheme = new Theme(this, prefs);
        if (newTheme.night != theme.night) {
            recreate();
            return;
        }
        applyBackground();
        if (background != null) background.setAnimating(true);
        reload();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (background != null) background.setAnimating(false);
    }

    @Override
    protected void onDestroy() {
        searchHandler.removeCallbacks(searchReload);
        try {
            unregisterReceiver(doneReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    // ---------- 界面 ----------

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(theme.bg);

        background = new FlowBackground(this);
        background.setNight(theme.night);
        background.setImageAlpha(prefs.bgAlpha());
        applyBackground();
        root.addView(background, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶栏
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(18), dp(14), dp(6));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("GotYou");
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.text);
        titleBox.addView(title);

        modeTag = new TextView(this);
        modeTag.setTextSize(10.5f);
        modeTag.setTextColor(theme.textDim);
        LinearLayout.LayoutParams mtlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mtlp.topMargin = dp(2);
        titleBox.addView(modeTag, mtlp);

        header.addView(titleBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnSettings = pill("设置", theme.accent, 0xFFFFFFFF);
        btnSettings.setOnClickListener(v -> {
            Anim.pressUp(v);
            openSettings();
        });
        header.addView(btnSettings);
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 一句话输入框
        GlassCard searchCard = new GlassCard(this);
        searchCard.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(18), dp(1));
        searchCard.setShadow(false);

        LinearLayout searchCol = new LinearLayout(this);
        searchCol.setOrientation(LinearLayout.VERTICAL);
        searchCol.setPadding(dp(14), dp(4), dp(14), dp(10));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        search = new EditText(this);
        search.setHint("说人话，比如：手机能跑的安卓脱壳工具");
        search.setHintTextColor(theme.textDim);
        search.setTextColor(theme.text);
        search.setTextSize(13.5f);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(0, dp(10), 0, dp(10));
        searchRow.addView(search, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnNet = pill("AI 搜", theme.chipOn, theme.chipOnText);
        btnNet.setOnClickListener(v -> { Anim.pressUp(v); intentSearch(); });
        searchRow.addView(btnNet);

        btnLink = pill("解析链接", theme.chipBg, theme.text);
        LinearLayout.LayoutParams linkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        linkLp.leftMargin = dp(6);
        btnLink.setLayoutParams(linkLp);
        btnLink.setOnClickListener(v -> { Anim.pressUp(v); linkSearch(); });
        searchRow.addView(btnLink);

        searchCol.addView(searchRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 理解回执：让用户看见 AI 把话拆成了什么
        echoLabel = new TextView(this);
        echoLabel.setTextSize(10.5f);
        echoLabel.setTextColor(theme.textDim);
        echoLabel.setVisibility(View.GONE);
        searchCol.addView(echoLabel);

        searchCard.addView(searchCol);
        content.addView(wrapCard(searchCard, dp(14), dp(4)));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                curQuery = e.toString().trim();
                // 防抖：输入法组合态下每次字母回调都查 2000 行会卡
                searchHandler.removeCallbacks(searchReload);
                searchHandler.postDelayed(searchReload, 220);
            }
        });
        search.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                intentSearch();
                return true;
            }
            return false;
        });

        // 视图模式：全部 / 收藏 / 国内可用
        modeBar = new ChipBar(this);
        modeBar.setPalette(theme.chipOn, theme.chipOnText,
                theme.chipBg, theme.textDim, theme.cardStroke);
        List<String> modes = new ArrayList<>();
        modes.add("全部");
        modes.add("收藏夹");
        modes.add("国内可用");
        modeBar.bind(modes, 1);
        modeBar.setSelectedSilently("全部");
        modeBar.setOnChipClick((chip, sel) -> {
            if (!sel) {
                viewMode = VIEW_ALL;
                modeBar.setSelectedSilently("全部");
            } else if (chip.equals("收藏夹")) {
                viewMode = VIEW_FAV;
            } else if (chip.equals("国内可用")) {
                viewMode = VIEW_CN;
            } else {
                viewMode = VIEW_ALL;
            }
            reload();
        });
        content.addView(boundChipWrap(modeBar, dp(2)));

        // 分组标签
        groupBar = new ChipBar(this);
        groupBar.setPalette(theme.chipOn, theme.chipOnText,
                theme.chipBg, theme.textDim, theme.cardStroke);
        groupBar.setOnChipClick((chip, selected) -> {
            curGroup = selected ? chip : "";
            reload();
        });
        content.addView(boundChipWrap(groupBar, 0));

        // 细分类标签（自动细分后的子类）
        catBar = new ChipBar(this);
        catBar.setPalette(theme.accent, theme.night ? 0xFF04203F : 0xFFFFFFFF,
                theme.chipBg, theme.textDim, theme.cardStroke);
        catBar.setOnChipClick((chip, selected) -> {
            curCat = selected ? chip : "";
            reload();
        });
        content.addView(boundChipWrap(catBar, 0));

        // 计数条 + 恢复隐藏
        LinearLayout countRow = new LinearLayout(this);
        countRow.setOrientation(LinearLayout.HORIZONTAL);
        countRow.setGravity(Gravity.CENTER_VERTICAL);
        countRow.setPadding(dp(20), dp(8), dp(16), dp(4));

        countLabel = new TextView(this);
        countLabel.setTextSize(11.5f);
        countLabel.setTextColor(theme.textDim);
        countRow.addView(countLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        hiddenBtn = new TextView(this);
        hiddenBtn.setTextSize(11f);
        hiddenBtn.setTextColor(theme.accent);
        hiddenBtn.setPadding(dp(8), dp(2), 0, dp(2));
        hiddenBtn.setOnClickListener(v -> showHiddenDialog());
        countRow.addView(hiddenBtn);
        content.addView(countRow);

        // 列表
        FrameLayout listHolder = new FrameLayout(this);
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new RepoAdapter(this, theme);
        adapter.setOnRepoClick(r -> {
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra(DetailActivity.EXTRA_FULL_NAME, r.fullName);
            startActivity(i);
        });
        adapter.setOnSwipeHide((r, position) -> {
            db.setHidden(r.fullName, true);
            adapter.removeAt(position);
            updateCounts();
            Toast.makeText(this, "已隐藏 " + r.fullName + "，列表上方「已隐藏 · 恢复」可找回",
                    Toast.LENGTH_SHORT).show();
        });
        adapter.setOnFavToggle((r, on) -> {
            db.setFav(r.fullName, on);
            Toast.makeText(this, on ? "已收藏 " + r.fullName : "已取消收藏",
                    Toast.LENGTH_SHORT).show();
            // 在收藏夹里取消收藏，这一行要立刻消失
            if (viewMode == VIEW_FAV && !on) reload();
        });
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int s) {
                if (background != null) background.setAnimating(s == SCROLL_STATE_IDLE);
            }
            @Override public void onScroll(AbsListView v, int a, int b, int c) {}
        });
        listHolder.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 空状态：提示 + 一条能直接出去的「清除筛选」
        LinearLayout emptyBox = new LinearLayout(this);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setVisibility(View.GONE);

        emptyLabel = new TextView(this);
        emptyLabel.setText("没有匹配的数据\n去设置里填令牌，或在上面说一句话搜");
        emptyLabel.setTextColor(theme.textDim);
        emptyLabel.setTextSize(13f);
        emptyLabel.setGravity(Gravity.CENTER);
        emptyLabel.setLineSpacing(dp(4), 1f);
        emptyBox.addView(emptyLabel);

        TextView clearFilter = pill("清除筛选", theme.chipBg, theme.text);
        LinearLayout.LayoutParams cfp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cfp.topMargin = dp(14);
        cfp.gravity = Gravity.CENTER;
        clearFilter.setLayoutParams(cfp);
        clearFilter.setOnClickListener(v -> { Anim.pressUp(v); clearFilters(); });
        emptyBox.addView(clearFilter);

        emptyHolder = emptyBox;
        listHolder.addView(emptyBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content.addView(listHolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 抓取浮层
        buildFetchPanel();
        root.addView(fetchPanel, new FrameLayout.LayoutParams(dp(240),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // 抓取按钮
        TextView fab = pill("抓取", theme.chipOn, theme.chipOnText);
        fab.setTextSize(14.5f);
        fab.setPadding(dp(26), dp(13), dp(26), dp(13));
        fab.setOnClickListener(v -> { Anim.pressUp(v); startFetch(); });
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        flp.rightMargin = dp(20);
        flp.bottomMargin = dp(28);
        root.addView(fab, flp);
        Anim.popIn(fab);

        Theme.keepImmersive(getWindow());
        setContentView(root);
    }

    private View wrapCard(View card, int hPad, int topPad) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(hPad, topPad, hPad, 0);
        wrap.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private View boundChipWrap(ChipBar bar, int padTop) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), padTop, dp(14), 0);
        android.widget.HorizontalScrollView hs = ChipBar.wrap(this, bar);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        wrap.addView(hs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)));
        return wrap;
    }

    private void buildFetchPanel() {
        fetchPanel = new GlassCard(this);
        fetchPanel.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(22), dp(1));
        fetchPanel.setGlow(theme.chipOn & 0x44FFFFFF, dp(90));
        fetchPanel.setVisibility(View.GONE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(20), dp(22), dp(20), dp(22));

        fetchText = new TextView(this);
        fetchText.setText("准备抓取…");
        fetchText.setTextSize(13f);
        fetchText.setTextColor(theme.text);
        fetchText.setGravity(Gravity.CENTER);
        box.addView(fetchText);

        fetchBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        fetchBar.setMax(100);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        blp.topMargin = dp(14);
        box.addView(fetchBar, blp);

        TextView cancel = pill("取消", theme.chipBg, theme.text);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(16);
        clp.gravity = Gravity.CENTER;
        cancel.setOnClickListener(v -> {
            Anim.pressUp(v);
            stopService(new Intent(this, FetchService.class));
            stopFetchUi();
        });
        box.addView(cancel, clp);

        fetchPanel.addView(box);
    }

    private void applyBackground() {
        String path = prefs.bgMode() == 1 ? prefs.bgImage() : "";
        if (path != null && !path.isEmpty() && new java.io.File(path).exists()) {
            Bitmap b = FlowBackground.decode(this, path, 1440);
            background.setImage(b);
        } else {
            background.setImage(null);
        }
        background.setImageAlpha(prefs.bgAlpha());
    }

    // ---------- 数据 ----------

    private void reload() {
        if (list == null) return;

        List<String> groups = db.distinctGroups();
        for (DbHelper.CustomGroup g : db.loadCustomGroups()) {
            if (!groups.contains(g.name)) groups.add(g.name);
        }
        // 列表没变就不重建，点标签后整条不会闪
        String gKey = groups.toString();
        if (!gKey.equals(lastGroupsKey)) {
            groupBar.bind(groups, 2);
            lastGroupsKey = gKey;
        }
        groupBar.setSelectedSilently(curGroup);

        // 细分类条：按「自动细分」的子类填，不是那 51 个大类
        List<String> subs = new ArrayList<>();
        for (Classifier.Cat c : Classifier.all()) {
            String sub = Classifier.subcat(c.key, "", "", "");
            if (sub != null && !sub.isEmpty() && !subs.contains(sub)) subs.add(sub);
        }
        String cKey = subs.toString();
        if (!cKey.equals(lastCatsKey)) {
            catBar.bind(subs, 2);
            lastCatsKey = cKey;
        }
        catBar.setSelectedSilently(curCat);

        List<RepoAdapter.Repo> rows = query();
        adapter.setData(rows);

        modeTag.setText(viewMode == VIEW_FAV ? "收藏夹"
                : viewMode == VIEW_CN ? "只看国内可用"
                : (prefs.sceneCnOnly() ? "默认过滤境外服务" : "全部数据"));
        updateCounts();
        emptyHolder.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (!rows.isEmpty() && list.getAlpha() < 1f) Anim.fadeIn(list);
    }

    /** 空状态下的出口：清掉搜索词、分组、细分类和视图模式。 */
    private void clearFilters() {
        curGroup = "";
        curCat = "";
        curQuery = "";
        viewMode = VIEW_ALL;
        if (search != null) search.setText("");
        if (modeBar != null) modeBar.setSelectedSilently("全部");
        searchHandler.removeCallbacks(searchReload);
        reload();
    }

    private void updateCounts() {
        int n = adapter.getCount();
        countLabel.setText(n + " 个仓库"
                + (curGroup.isEmpty() ? "" : "  ·  " + curGroup)
                + (curCat.isEmpty() ? "" : "  ·  " + curCat));
        int hidden = db.hiddenCount();
        hiddenBtn.setText(hidden > 0 ? ("已隐藏 " + hidden + " · 恢复") : "");
        hiddenBtn.setVisibility(hidden > 0 ? View.VISIBLE : View.GONE);
    }

    private List<RepoAdapter.Repo> query() {
        List<RepoAdapter.Repo> out = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT full_name,url,descr,lang,topics,stars,forks,issues,pushed_at,archived," +
                        "groups,score,avail,note,fav,IFNULL(deep_score,0) FROM repo WHERE 1=1");
        List<String> args = new ArrayList<>();

        if (viewMode == VIEW_FAV) {
            // 收藏夹里隐藏过的也要排除，否则隐藏后重新进来又冒出来
            sql.append(" AND IFNULL(fav,0)=1 AND IFNULL(hidden,0)=0");
        } else {
            sql.append(" AND IFNULL(hidden,0)=0");
        }

        if (viewMode == VIEW_CN) {
            sql.append(" AND avail IN ('ok','unknown')");
        } else if (prefs.sceneCnOnly()) {
            // 场景过滤：除非用户主动看全部，否则不展示必须境外服务的
            sql.append(" AND IFNULL(avail,'') <> 'block'");
        }

        if (!curQuery.isEmpty()) {
            sql.append(" AND (full_name LIKE ? OR descr LIKE ? OR lang LIKE ? OR topics LIKE ?)");
            String like = "%" + curQuery + "%";
            args.add(like); args.add(like); args.add(like); args.add(like);
        }
        if (!curGroup.isEmpty()) {
            sql.append(" AND groups LIKE ?");
            args.add("%" + curGroup + "%");
        }
        sql.append(" ORDER BY score DESC, stars DESC LIMIT 2000");

        try (Cursor c = db.db().rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                RepoAdapter.Repo r = new RepoAdapter.Repo();
                r.fullName = c.getString(0);
                r.url = c.getString(1);
                r.descr = c.getString(2);
                r.lang = c.getString(3);
                r.topics = c.getString(4);
                r.stars = c.getInt(5);
                r.forks = c.getInt(6);
                r.issues = c.getInt(7);
                r.pushedAt = c.getString(8);
                r.archived = c.getInt(9) == 1;
                r.groups = c.getString(10);
                r.score = c.getDouble(11);
                r.avail = c.getString(12);
                r.note = c.getString(13);
                r.fav = c.getInt(14) == 1;

                r.catKey = Classifier.classify(r.fullName, r.descr, r.topics, r.groups);
                r.subcat = Classifier.subcat(r.catKey, r.fullName, r.descr, r.topics);

                if (!curCat.isEmpty() && !curCat.equals(r.subcat)) continue;
                out.add(r);
            }
        }
        return out;
    }

    // ---------- 抓取 ----------

    private void startFetch() {
        if (fetching) return;
        if (!hasToken()) {
            Toast.makeText(this, "先去设置里填 GitHub 令牌", Toast.LENGTH_LONG).show();
            openSettings();
            return;
        }
        fetching = true;
        fetchPanel.setVisibility(View.VISIBLE);
        Anim.popIn(fetchPanel);
        fetchBar.setProgress(0);
        fetchText.setText("准备抓取…");
        FetchService.start(this, 200, true);
    }

    private boolean hasToken() {
        return !new TokenPool(this, prefs).isEmpty();
    }

    /** 打开设置，顺手把当前列表带过去，导出范围里才能选「当前列表」。 */
    private void openSettings() {
        Intent i = new Intent(this, SettingsActivity.class);
        if (adapter != null) {
            List<RepoAdapter.Repo> items = adapter.items();
            String[] names = new String[items.size()];
            for (int k = 0; k < items.size(); k++) names[k] = items.get(k).fullName;
            i.putExtra(SettingsActivity.EXTRA_CURRENT_NAMES, names);
        }
        startActivity(i);
    }

    /**
     * 解析 GitHub 链接：库里已有就直接开详情；
     * 没有就先拉一次元数据，拉不到也给一个能看的详情页。
     */
    private void linkSearch() {
        final String input = search == null ? "" : search.getText().toString().trim();
        final String full = GitHubLink.normalizeRepo(input);
        if (full == null) {
            Toast.makeText(this, "请粘贴 GitHub 链接或 owner/repo，例如 https://github.com/owner/repo",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // 链接留在搜索框里会把列表当成关键词过滤，进详情前先清掉
        if (search != null) search.setText("");
        curQuery = "";
        String existing = null;
        try {
            existing = existingName(full);
        } catch (Exception ignored) {
            // 查库失败就按「没有」处理，后面拉不到再最小入库
        }
        if (existing != null) {
            openDetail(existing);
            return;
        }

        if (btnLink != null) {
            btnLink.setEnabled(false);
            btnLink.setText("解析中…");
        }
        Toast.makeText(this, "正在解析 " + full, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean fetched = false;
            final String[] target = {full};
            try {
                JSONObject o = new Fetcher(db, prefs).fetchRepo(full);
                String fn = o.optString("full_name", "");
                if (!fn.isEmpty()) target[0] = fn;
                fetched = true;
            } catch (Exception ignored) {
                // 拉不到就走下面的最小入库
            }
            if (!fetched) {
                try {
                    List<Backup.Row> one = new ArrayList<>();
                    one.add(new Backup.Row(target[0], "", "https://github.com/" + target[0]));
                    db.importRows(one);
                } catch (Exception ignored) {
                    // 入库失败也照样开详情，详情页能自己读 README
                }
            }
            final boolean ok = fetched;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (btnLink != null) {
                    btnLink.setEnabled(true);
                    btnLink.setText("解析链接");
                }
                reload();
                if (!ok) {
                    Toast.makeText(this, "没拉到元数据，已按链接生成基础详情页",
                            Toast.LENGTH_LONG).show();
                }
                openDetail(target[0]);
            });
        }, "link-parse").start();
    }

    /** 返回库里实际存的名字；SQLite 主键区分大小写，这里按不区分查。 */
    private String existingName(String full) {
        try (Cursor c = db.db().rawQuery(
                "SELECT full_name FROM repo WHERE full_name=? COLLATE NOCASE LIMIT 1",
                new String[]{full})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    private void openDetail(String full) {
        Intent i = new Intent(this, DetailActivity.class);
        i.putExtra(DetailActivity.EXTRA_FULL_NAME, full);
        startActivity(i);
    }

    private void stopFetchUi() {
        fetching = false;
        if (fetchPanel.getVisibility() == View.VISIBLE) {
            Anim.popOut(fetchPanel, () -> fetchPanel.setVisibility(View.GONE));
        }
    }

    /**
     * 一句话搜索：先本地拆意图，给用户看回执，再按意图发请求。
     * 二档档位时抓完立刻读 README 复筛。
     */
    private void intentSearch() {
        if (searching) {
            Toast.makeText(this, "上一句还在搜，稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        final String q = search.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "先说一句你要什么", Toast.LENGTH_SHORT).show();
            return;
        }

        searching = true;
        if (btnNet != null) {
            btnNet.setEnabled(false);
            btnNet.setText("搜索中…");
        }

        final IntentParser.Intent intent = IntentParser.parse(q);
        prefs.setLastIntent(q);

        if (intent.wantCn) prefs.setSceneCnOnly(true);

        TextView echo = echoLabel;
        if (echo != null) {
            echo.setVisibility(View.VISIBLE);
            echo.setText(intent.echo);
        }

        Toast.makeText(this, hasToken() ? "正在按你的描述搜…"
                : "没填令牌，按匿名额度搜，会慢一点", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                Fetcher f = new Fetcher(db, prefs);
                int got = 0;
                // 多个关键词用 OR 合成一条查询，省额度
                String or = Fetcher.orQuery(intent.keywords, 5);
                if (!or.isEmpty()) {
                    List<JSONObject> items = f.searchQuery(or + " stars:>50", 50);
                    for (JSONObject o : items) {
                        f.saveSingle(o, "AI 搜索");
                        got++;
                    }
                }
                // 分类补充查询：再补一轮，保证不漏
                for (int i = 0; i < Math.min(2, intent.cats.size()); i++) {
                    String key = intent.cats.get(i);
                    String[] extra = intentKeywordsFor(key);
                    if (extra == null) continue;
                    String q2 = Fetcher.orQuery(java.util.Arrays.asList(extra), 3);
                    if (q2.isEmpty()) continue;
                    List<JSONObject> more = f.searchQuery(q2 + " stars:>200", 30);
                    for (JSONObject o : more) {
                        f.saveSingle(o, "AI 搜索");
                        got++;
                    }
                }

                final int total = got;
                runOnUiThread(() -> {
                    reload();
                    Toast.makeText(MainActivity.this,
                            "入库 " + total + " 条", Toast.LENGTH_SHORT).show();
                });

                // 二档：读 README 再筛一遍
                if (prefs.filterTier() == 1) {
                    final int budget = prefs.deepBudget();
                    f.deepFilter(intent, budget, new Fetcher.DeepProgress() {
                        @Override public void onDeep(int i, int t, String name, int matched) {
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "精筛 " + i + "/" + t + "：" + name, Toast.LENGTH_SHORT).show());
                        }
                        @Override public void onDeepDone(int checked, int kept, String err) {
                            runOnUiThread(() -> {
                                reload();
                                Toast.makeText(MainActivity.this,
                                        "精筛完成，读了 " + checked + " 个 README", Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "搜索失败：" + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                runOnUiThread(this::endSearch);
            }
        }, "intent-search").start();
    }

    /** 搜索线程收尾：不管成功失败都恢复按钮，避免卡在「搜索中…」。 */
    private void endSearch() {
        searching = false;
        if (btnNet != null) {
            btnNet.setEnabled(true);
            btnNet.setText("AI 搜");
        }
    }

    private String[] intentKeywordsFor(String catKey) {
        // 复用 IntentParser 里各分类的补充检索词
        switch (catKey == null ? "" : catKey) {
            case "mobile-re": return new String[]{"android reverse", "frida", "apk"};
            case "reverse-eng": return new String[]{"reverse engineering", "decompiler"};
            case "crack-tool": return new String[]{"keygen", "crackme"};
            case "ai-pentest": return new String[]{"pentest", "red team"};
            case "crawler": return new String[]{"crawler", "scraper"};
            case "llm-gateway": return new String[]{"llm gateway", "one-api"};
            case "mcp-server": return new String[]{"mcp server"};
            case "claude-skill": return new String[]{"agent skill", "claude code"};
            case "rag": return new String[]{"rag", "vector database"};
            case "image-gen": return new String[]{"stable diffusion", "comfyui"};
            case "audio-tts": return new String[]{"tts", "voice clone"};
            case "asr": return new String[]{"whisper", "speech recognition"};
            case "workflow": return new String[]{"workflow automation"};
            case "ocr": return new String[]{"ocr", "document parsing"};
            case "vm": return new String[]{"emulator", "qemu"};
            case "proxy-vpn": return new String[]{"tunnel", "frp"};
            case "quant": return new String[]{"quantitative trading"};
            case "uncensored-model": return new String[]{"uncensored", "abliteration"};
            case "prompt-collection": return new String[]{"awesome prompts"};
            case "ai-ide": return new String[]{"ai coding", "code assistant"};
            case "finetune": return new String[]{"lora", "fine-tuning"};
            case "gguf-tool": return new String[]{"gguf", "quantization"};
            case "deploy-accel": return new String[]{"vllm", "onnx"};
            case "chat-ui": return new String[]{"chat ui", "webui"};
            case "browser-agent": return new String[]{"browser automation"};
            case "hardware-firmware": return new String[]{"firmware"};
            default: return null;
        }
    }

    // ---------- 隐藏项管理 ----------

    private void showHiddenDialog() {
        final List<String[]> rows = new ArrayList<>();
        try (Cursor c = db.db().rawQuery(
                "SELECT full_name,descr FROM repo WHERE hidden=1 ORDER BY last_seen DESC LIMIT 200",
                null)) {
            while (c.moveToNext()) {
                rows.add(new String[]{c.getString(0), c.getString(1)});
            }
        }
        if (rows.isEmpty()) {
            Toast.makeText(this, "没有隐藏项", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        sc.addView(inner);
        box.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));

        for (final String[] r : rows) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            TextView n = new TextView(this);
            n.setText(r[0]);
            n.setTextSize(12.5f);
            n.setTextColor(theme.text);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.addView(n, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView back = pill("恢复", theme.chipBg, theme.text);
            back.setOnClickListener(v -> {
                db.setHidden(r[0], false);
                Toast.makeText(this, "已恢复 " + r[0], Toast.LENGTH_SHORT).show();
            });
            line.addView(back);

            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.bottomMargin = dp(6);
            inner.addView(line, llp);
        }

        new AlertDialog.Builder(this)
                .setTitle("已隐藏 " + rows.size() + " 个")
                .setView(box)
                .setPositiveButton("全部恢复", (d, w) -> {
                    db.clearHidden();
                    reload();
                    Toast.makeText(this, "已全部恢复", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", (d, w) -> reload())
                .show();
    }

    // ---------- 工具 ----------

    private TextView pill(String text, int bg, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fg);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(20));
        tv.setBackground(g);
        return tv;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
