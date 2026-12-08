package dev.astral;

import java.util.*;

/** Version-independent logic for the Base Finder module. No Minecraft imports. */
public final class BaseFinderCore {

    /** Adapter over one loaded chunk. x and z are 0-15; ids look like "minecraft:stone". */
    public interface ChunkView {
        int chunkX();
        int chunkZ();
        int minY();
        int maxY(); // exclusive
        String blockId(int x, int y, int z);
    }

    public enum Level {
        LOW(0x55FF55), MEDIUM(0xFFFF55), HIGH(0xFFAA00), VERY_HIGH(0xFF5555);
        public final int rgb;
        Level(int rgb) { this.rgb = rgb; }
        static Level of(int score) {
            return score >= 75 ? VERY_HIGH : score >= 50 ? HIGH : score >= 30 ? MEDIUM : LOW;
        }
    }

    public static final class Settings {
        public boolean enabled = true;
        public double sensitivity = 1.0;   // 0.25 - 3.0
        public float opacity = 0.8f;       // 0 - 1
        public float thickness = 2.0f;     // line width
        public int minScore = 15;          // chunks below this are not shown

        public int argb(Level level) {
            int a = Math.round(Math.max(0f, Math.min(1f, opacity)) * 255);
            return (a << 24) | level.rgb;
        }
    }

    public record Pos(int x, int z) {}

    /** Raw measurements, kept so scores can be recomputed without rescanning. */
    public record Stats(int artificial, int lined) {}

    public record Hit(Pos pos, int score, Level level, double distance, boolean marked) {
        public String label() {
            return String.format(Locale.ROOT, "Chunk %d, %d | %d%% | %.0fm%s",
                    pos.x(), pos.z(), score, distance, marked ? " | marked" : "");
        }
    }

    // Blocks that rarely generate naturally. Villages and other structures still trigger some.
    private static final Set<String> EXACT = Set.of(
            "crafting_table", "furnace", "blast_furnace", "smoker", "chest", "trapped_chest",
            "ender_chest", "barrel", "hopper", "dropper", "dispenser", "observer", "piston",
            "sticky_piston", "redstone_wire", "repeater", "comparator", "beacon", "anvil",
            "enchanting_table", "brewing_stand", "torch", "wall_torch", "lantern", "ladder",
            "scaffolding", "farmland", "glass", "bricks");
    private static final List<String> SUFFIXES = List.of(
            "_planks", "_concrete", "_wool", "_bed", "shulker_box", "_glass", "_glass_pane",
            "_door", "_trapdoor", "_sign", "_carpet");

    private final Map<Pos, Stats> stats = new HashMap<>();
    private final Set<Pos> marked = new HashSet<>();
    private final Set<Pos> dismissed = new HashSet<>();
    public final Settings settings = new Settings();

    static boolean isArtificial(String id) {
        String name = id.substring(id.indexOf(':') + 1);
        if (EXACT.contains(name)) return true;
        for (String s : SUFFIXES) if (name.endsWith(s)) return true;
        return false;
    }

    /** Scan one chunk. Pass localWorld = true only for an integrated single-player server. */
    public void scan(ChunkView c, boolean localWorld) {
        if (!localWorld || !settings.enabled) return;
        int artificial = 0, lined = 0;
        for (int y = c.minY(); y < c.maxY(); y++) {
            boolean[][] a = new boolean[16][16];
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++)
                    a[x][z] = isArtificial(c.blockId(x, y, z));
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) {
                    if (!a[x][z]) continue;
                    artificial++;
                    // Middle of a straight run of 3: walls, floors, rows of storage.
                    if ((x > 0 && x < 15 && a[x - 1][z] && a[x + 1][z])
                            || (z > 0 && z < 15 && a[x][z - 1] && a[x][z + 1])) lined++;
                }
        }
        stats.put(new Pos(c.chunkX(), c.chunkZ()), new Stats(artificial, lined));
    }

    /** 0-100: amount of artificial blocks, straight-line shapes, and contrast with neighbors. */
    int score(Pos p) {
        Stats s = stats.get(p);
        if (s == null || s.artificial() == 0) return 0;
        double amount = Math.min(1.0, s.artificial() / 150.0);
        double shape = Math.min(1.0, s.lined() / 50.0);
        double sum = 0;
        int n = 0;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                Stats o = (dx == 0 && dz == 0) ? null : stats.get(new Pos(p.x() + dx, p.z() + dz));
                if (o != null) { sum += o.artificial(); n++; }
            }
        double around = n == 0 ? 0 : sum / n;
        double contrast = Math.max(0, s.artificial() - around) / s.artificial();
        double raw = 55 * amount + 30 * shape + 15 * contrast * amount;
        return (int) Math.round(Math.min(100, raw * settings.sensitivity));
    }

    /** Highlights to draw, nearest first. Empty outside single-player or when disabled. */
    public List<Hit> hits(double playerX, double playerZ, boolean localWorld) {
        if (!localWorld || !settings.enabled) return List.of();
        List<Hit> out = new ArrayList<>();
        for (Pos p : stats.keySet()) {
            if (dismissed.contains(p)) continue;
            int score = score(p);
            boolean m = marked.contains(p);
            if (score < settings.minScore && !m) continue;
            double d = Math.hypot(p.x() * 16 + 8 - playerX, p.z() * 16 + 8 - playerZ);
            out.add(new Hit(p, score, Level.of(score), d, m));
        }
        out.sort(Comparator.comparingDouble(Hit::distance));
        return out;
    }

    public void toggleMark(Pos p) { if (!marked.remove(p)) { marked.add(p); dismissed.remove(p); } }
    public void dismiss(Pos p) { dismissed.add(p); marked.remove(p); }
    public void restoreDismissed() { dismissed.clear(); }

    /** Call on world change so data never carries between worlds. */
    public void clear() { stats.clear(); marked.clear(); dismissed.clear(); }
}
