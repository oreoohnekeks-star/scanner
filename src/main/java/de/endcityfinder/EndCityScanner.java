package de.endcityfinder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Findet End-Cities über den Weltgenerator, ohne Chunks zu laden.
 * Alle Felder gehören dem Client-Thread; die Berechnung läuft in kleinen
 * Paketen auf dem Server-Thread, damit das Spiel nicht ruckelt.
 */
final class EndCityScanner {
    private static final int RADIUS = 5000;
    private static final int BATCH_SIZE = 25;
    private static final int RESCAN_DISTANCE = 160;

    /** Geprüfter Chunk -> Position der Stadt, oder leer. */
    private final Map<ChunkPos, Optional<BlockPos>> cache = new HashMap<>();
    private final ArrayDeque<ChunkPos> queue = new ArrayDeque<>();
    private IntegratedServer server;
    private BlockPos center;
    private boolean busy;
    private int total;

    void tick(Minecraft client) {
        IntegratedServer current = client.getSingleplayerServer();
        if (current != server) {
            server = current;
            cache.clear();
            queue.clear();
            center = null;
            busy = false;
        }

        LocalPlayer player = client.player;
        if (server == null || player == null || player.level().dimension() != Level.END) {
            return;
        }
        ServerLevel end = server.getLevel(Level.END);
        if (end == null) {
            return;
        }

        BlockPos pos = player.blockPosition();
        if (center == null || Math.hypot(pos.getX() - center.getX(), pos.getZ() - center.getZ()) > RESCAN_DISTANCE) {
            center = pos;
            fillQueue(end);
        }
        if (busy || queue.isEmpty()) {
            return;
        }

        List<ChunkPos> batch = new ArrayList<>(BATCH_SIZE);
        while (batch.size() < BATCH_SIZE && !queue.isEmpty()) {
            batch.add(queue.poll());
        }
        busy = true;
        IntegratedServer target = server;
        target.execute(() -> {
            Map<ChunkPos, Optional<BlockPos>> results = new HashMap<>();
            try {
                for (ChunkPos chunk : batch) {
                    results.put(chunk, locate(target, end, chunk));
                }
            } catch (Exception e) {
                System.err.println("[EndCityFinder] Fehler bei der Suche: " + e);
                e.printStackTrace();
            }
            client.execute(() -> {
                if (server == target) {
                    cache.putAll(results);
                    busy = false;
                }
            });
        });
    }

    private void fillQueue(ServerLevel end) {
        queue.clear();
        StructureSet set = end.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
                .getValueOrThrow(BuiltinStructureSets.END_CITIES);
        if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)) {
            total = 0;
            return;
        }

        int spacing = placement.spacing();
        int regions = (RADIUS >> 4) / spacing + 2;
        int centerX = Math.floorDiv(center.getX() >> 4, spacing);
        int centerZ = Math.floorDiv(center.getZ() >> 4, spacing);
        List<ChunkPos> candidates = new ArrayList<>();

        for (int x = centerX - regions; x <= centerX + regions; x++) {
            for (int z = centerZ - regions; z <= centerZ + regions; z++) {
                ChunkPos chunk = placement.getPotentialStructureChunk(end.getSeed(), x * spacing, z * spacing);
                double dx = chunk.getMiddleBlockX() - center.getX();
                double dz = chunk.getMiddleBlockZ() - center.getZ();
                // etwas Reserve, weil du dich bis zum nächsten Scan bewegst
                if (Math.hypot(dx, dz) <= RADIUS + RESCAN_DISTANCE + 16 && !cache.containsKey(chunk)) {
                    candidates.add(chunk);
                }
            }
        }
        // Nahe Chunks zuerst, damit die Liste sofort brauchbar ist
        candidates.sort(Comparator.comparingDouble(c ->
                Math.hypot(c.getMiddleBlockX() - center.getX(), c.getMiddleBlockZ() - center.getZ())));
        queue.addAll(candidates);
        total = candidates.size();
    }

    /** Läuft auf dem Server-Thread. Prüft Biom und Geländehöhe wie die Weltgenerierung. */
    private static Optional<BlockPos> locate(IntegratedServer server, ServerLevel end, ChunkPos chunk) {
        StructureSet set = end.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
                .getValueOrThrow(BuiltinStructureSets.END_CITIES);
        if (!set.placement().isStructureChunk(end.getChunkSource().getGeneratorState(), chunk.x, chunk.z)) {
            return Optional.empty();
        }
        Structure city = end.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValueOrThrow(BuiltinStructures.END_CITY);
        Structure.GenerationContext context = new Structure.GenerationContext(
                end.registryAccess(),
                end.getChunkSource().getGenerator(),
                end.getChunkSource().getGenerator().getBiomeSource(),
                end.getChunkSource().randomState(),
                server.getStructureManager(),
                end.getSeed(),
                chunk,
                end,
                city.biomes()::contains);
        return city.findValidGenerationPoint(context).map(Structure.GenerationStub::position);
    }

    boolean isScanning() {
        return busy || !queue.isEmpty();
    }

    int progress() {
        return total == 0 ? 100 : 100 * (total - queue.size()) / total;
    }

    List<BlockPos> nearest(double x, double z, int limit) {
        return cache.values().stream()
                .flatMap(Optional::stream)
                .filter(p -> Math.hypot(p.getX() - x, p.getZ() - z) <= RADIUS)
                .sorted(Comparator.comparingDouble(p -> Math.hypot(p.getX() - x, p.getZ() - z)))
                .limit(limit)
                .toList();
    }
}
