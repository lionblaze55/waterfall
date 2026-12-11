package app.waterfall.launcher;
import android.content.*;
import java.util.*;
/** Desktop-JVM checks for the favorites, folder and backup logic. Run with tests/run.sh. */
public class PrefsTest {
  static class Mem implements SharedPreferences {
    final HashMap<String,Object> m = new HashMap<>();
    public Map<String,?> getAll(){ return new HashMap<>(m); }
    public String getString(String k, String d){ Object v=m.get(k); return v==null?d:(String)v; }
    @SuppressWarnings("unchecked") public Set<String> getStringSet(String k, Set<String> d){ Object v=m.get(k); return v==null?d:(Set<String>)v; }
    public int getInt(String k,int d){ Object v=m.get(k); return v==null?d:(Integer)v; }
    public long getLong(String k,long d){ return d; } public float getFloat(String k,float d){ return d; }
    public boolean getBoolean(String k, boolean d){ Object v=m.get(k); return v==null?d:(Boolean)v; }
    public boolean contains(String k){ return m.containsKey(k); }
    public Editor edit(){ return new Editor(){
      public Editor putString(String k,String v){ m.put(k,v); return this; } public Editor putStringSet(String k,Set<String> v){ m.put(k,v); return this; }
      public Editor putInt(String k,int v){ m.put(k,v); return this; } public Editor putLong(String k,long v){ return this; } public Editor putFloat(String k,float v){ return this; }
      public Editor putBoolean(String k,boolean v){ m.put(k,v); return this; } public Editor remove(String k){ m.remove(k); return this; } public Editor clear(){ m.clear(); return this; }
      public boolean commit(){ return true; } public void apply(){} }; }
    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){} public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
  }
  static String dump(Prefs p){ StringBuilder b=new StringBuilder(); for (Prefs.Fav f: p.favs){ if(f.isFolder()) b.append("[").append(f.name).append(":").append(f.apps).append("] "); else b.append(f.app).append(" "); } return b.toString().trim(); }
  static int failures;
  static void check(String what, String got, String want){ if(!got.equals(want)) failures++; System.out.println((got.equals(want)?"ok   ":"FAIL ")+what+": "+got+(got.equals(want)?"":"   (want "+want+")")); }
  public static void main(String[] a) throws Exception {
    final Mem mem = new Mem();
    Prefs p = new Prefs(mem);
    for (String k : new String[]{"A","B","C","D","E"}) p.addFavorite(k);
    p.addFavorite("B");
    check("add", dump(p), "A B C D E");
    p.moveFav(p.favs.get(0), p.favs.get(2), true);  check("move A after C", dump(p), "B C A D E");
    p.moveFav(p.favs.get(4), p.favs.get(0), false); check("move E before B", dump(p), "E B C A D");
    Prefs.Fav f = p.newFolder("Fun", "C");            check("new folder from C", dump(p), "E B [Fun:[C]] A D");
    p.moveToFolder("D", f);                           check("D into folder", dump(p), "E B [Fun:[C, D]] A");
    check("isFavorite(D)", ""+p.isFavorite("D"), "true"); check("folderOf(D)", p.folderOf("D").name, "Fun");
    p.removeFromFolder("C", f);                       check("C out of folder", dump(p), "E B [Fun:[D]] C A");
    p.moveFav(f, p.favs.get(4), true);                check("folder to end", dump(p), "E B C A [Fun:[D]]");
    p.hidden.add("Z"); p.saveHidden(); p.renames.put("A","Alpha"); p.saveRenames(); p.put(Prefs.DIM, 40); p.put(Prefs.MIRROR, true); p.put(Prefs.FONT, "serif");
    String json = p.exportJson();
    Prefs q = new Prefs(new Mem());
    q.importJson(json);
    check("import favs", dump(q), "E B C A [Fun:[D]]"); check("import hidden", ""+q.hidden, "[Z]"); check("import rename", ""+q.renames, "{A=Alpha}");
    check("import dim/mirror/font", q.i(Prefs.DIM,0)+"/"+q.b(Prefs.MIRROR,false)+"/"+q.s(Prefs.FONT,""), "40/true/serif");
    q.deleteFolder(q.favs.get(4));                    check("delete folder", dump(q), "E B C A D");
    q.removeFavorite("B");                            check("remove B", dump(q), "E C A D");
    try { q.importJson("{\"x\":1}"); check("reject bad file","accepted","rejected"); } catch (Exception e) { check("reject bad file","rejected","rejected"); }
    // reload from storage
    Prefs r = new Prefs(mem); check("persisted reload", dump(r), "E B C A [Fun:[D]]");
    // search ranking and name normalisation
    check("norm accents", AppEntry.norm("  \u00c9couteurs "), "ECOUTEURS");
    if (failures > 0) { System.out.println(failures + " FAILED"); System.exit(1); }
    System.out.println("all passed");
  }
}
