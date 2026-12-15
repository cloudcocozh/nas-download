package com.cloudcoco.mteam;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Site categories retain their parent relationships and upstream ordering. */
final class CategoryPicker {
  interface Selection { void select(String id, String name); }
  static final class Node {
    final String id, key, parentId, name;
    final int order;
    String mode;
    Node parent;
    final List<Node> children = new ArrayList<>();
    Node(JSONObject c) {
      id = c.optString("id"); key = c.optString("category_id", id.substring(4));
      parentId = c.optString("parent_id"); name = c.optString("name"); mode = c.optString("mode");
      order = c.optInt("order", Integer.MAX_VALUE);
    }
  }
  static List<Node> tree(JSONArray categories) {
    Map<String, Node> nodes = new LinkedHashMap<>();
    if (categories != null) for (int i = 0; i < categories.length(); i++) {
      JSONObject c = categories.optJSONObject(i);
      if (c != null && c.optString("id").startsWith("cat:")) {
        Node node = new Node(c); if (!nodes.containsKey(node.key)) nodes.put(node.key, node);
      }
    }
    List<Node> roots = new ArrayList<>();
    for (Node node : nodes.values()) {
      Node parent = nodes.get(node.parentId);
      Set<String> visited = new HashSet<>(); visited.add(node.key);
      Node cursor = parent;
      boolean cycle = false;
      while (cursor != null) {
        if (!visited.add(cursor.key)) { cycle = true; break; }
        cursor = nodes.get(cursor.parentId);
      }
      if (parent == null || cycle) roots.add(node);
      else { node.parent = parent; parent.children.add(node); }
    }
    for (Node node : nodes.values()) {
      Node cursor = node;
      while (cursor.mode.isEmpty() && cursor.parent != null) cursor = cursor.parent;
      if (node.mode.isEmpty()) node.mode = cursor.mode.isEmpty() ? "normal" : cursor.mode;
      node.children.sort(Comparator.comparingInt(n -> n.order));
    }
    roots.sort(Comparator.comparingInt(n -> n.order));
    return roots;
  }

  private final Activity host;
  private final String selected;
  private final Selection selection;
  private final List<Node> roots;
  private final Set<String> expanded = new HashSet<>();
  private final LinearLayout choices;
  private final EditText search;
  private final AlertDialog dialog;

  CategoryPicker(Activity activity, JSONArray categories, String current, Selection callback) {
    host = activity; selection = callback; roots = tree(categories);
    String canonical = current;
    String aliasRoot = current.equals("movie") ? "100" : current.equals("tvshow") ? "105"
        : current.equals("music") ? "110" : current.equals("anime") ? "449" : "";
    for (Node root : roots) if (root.key.equals(aliasRoot)) canonical = root.id;
    selected = canonical;
    // Only legacy servers without exact categories use broad aliases as selectable children.
    if (roots.isEmpty() && categories != null) for (int i = 0; i < categories.length(); i++) {
      JSONObject c = categories.optJSONObject(i);
      if (c == null || c.optString("id").equals("normal") || c.optString("id").equals("adult")) continue;
      try {
        JSONObject legacy = new JSONObject(c.toString()).put("id", "cat:" + c.optString("id")).put("mode", "normal");
        roots.add(new Node(legacy));
      } catch (JSONException ignored) { }
    }
    for (Node root : roots) expandSelection(root);
    if (current.equals("normal") || current.equals("adult")) expanded.add(current);
    LinearLayout box = column(); box.setPadding(dp(16), 0, dp(16), 0);
    search = new EditText(host); search.setTextColor(SuiteTheme.get(host).ink); search.setHintTextColor(SuiteTheme.get(host).muted); search.setSingleLine(); search.setHint("搜索分类名称…");ClearableSearch.attach(search); box.addView(search);
    ScrollView scroll = new ScrollView(host); choices = column(); scroll.addView(choices);
    int height = Math.min(480, (int)(host.getResources().getDisplayMetrics().heightPixels / host.getResources().getDisplayMetrics().density * .58));
    box.addView(scroll, new LinearLayout.LayoutParams(-1, dp(height)));
    dialog = new com.cloudcoco.mteam.SuiteDialog.Builder(host).setTitle("全部分区与分类").setView(box).setNegativeButton("关闭", null).create();
    search.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
      public void onTextChanged(CharSequence s, int start, int before, int count) { render(); }
      public void afterTextChanged(android.text.Editable e) { }
    });
    render();
  }
  void show() { dialog.show(); }
  private int dp(int n) { return Math.round(n * host.getResources().getDisplayMetrics().density); }
  private LinearLayout column() { LinearLayout v = new LinearLayout(host); v.setOrientation(LinearLayout.VERTICAL); return v; }
  private boolean expandSelection(Node node) {
    boolean found = node.id.equals(selected) || node.id.equals("cat:" + selected);
    for (Node child : node.children) found |= expandSelection(child);
    if (found) { expanded.add(node.id); expanded.add(node.mode); }
    return found;
  }
  private boolean matches(Node node, String q) {
    if (node.name.toLowerCase(Locale.ROOT).contains(q)) return true;
    for (Node child : node.children) if (matches(child, q)) return true;
    return false;
  }
  private void option(String title, int depth, Runnable click) {
    Button b = new Button(host); b.setText(title); MteamAppearance.flatButton(b); b.setAllCaps(false);
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); b.setPadding(dp(12 + 18 * depth), 0, dp(8), 0);
    b.setOnClickListener(v -> click.run()); choices.addView(b, new LinearLayout.LayoutParams(-1, -2));
  }
  private void select(String id, String name) {
    // Preserve broad IDs for legacy-only rows.
    if (id.matches("cat:(movie|tvshow|music|anime)")) id = id.substring(4);
    selection.select(id, name); dialog.dismiss();
  }
  private void toggle(String id) { if (!expanded.remove(id)) expanded.add(id); render(); }
  private void node(Node n, int depth, String q) {
    if (!matches(n, q)) return;
    if (n.children.isEmpty()) {
      option((n.id.equals(selected) ? "✓ " : "") + n.name, depth, () -> select(n.id, n.name)); return;
    }
    boolean open = !q.isEmpty() || expanded.contains(n.id);
    option((open ? "▾ " : "▸ ") + n.name, depth, () -> toggle(n.id));
    if (!open) return;
    option((n.id.equals(selected) ? "✓ " : "") + "全部" + n.name, depth + 1, () -> select(n.id, n.name));
    String childQuery = n.name.toLowerCase(Locale.ROOT).contains(q) ? "" : q;
    for (Node child : n.children) node(child, depth + 1, childQuery);
  }
  private void render() {
    choices.removeAllViews(); String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
    if (q.isEmpty()) option((selected.isEmpty() ? "✓ " : "") + "全部资源", 0, () -> select("", "全部分类"));
    for (String mode : new String[] {"normal", "adult"}) {
      String name = mode.equals("normal") ? "普通区" : "成人区";
      boolean visible = q.isEmpty() || name.contains(q);
      for (Node n : roots) if (mode.equals(n.mode) && matches(n, q)) visible = true;
      if (!visible) continue;
      boolean open = !q.isEmpty() || expanded.contains(mode);
      option((open ? "▾ " : "▸ ") + name, 0, () -> toggle(mode));
      if (!open) continue;
      option((selected.equals(mode) ? "✓ " : "") + "全部" + name, 1, () -> select(mode, name));
      String childQuery = name.contains(q) ? "" : q;
      for (Node n : roots) if (mode.equals(n.mode)) node(n, 1, childQuery);
    }
    if (choices.getChildCount() == 0) {
      TextView empty = new TextView(host); empty.setText("没有匹配的分类"); choices.addView(empty);
    }
  }
}
