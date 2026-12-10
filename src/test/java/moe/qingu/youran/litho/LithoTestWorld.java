package moe.qingu.youran.litho;

import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

import java.util.HashMap;
import java.util.Map;

/** 测试用的服务端世界：区块都在内存里（要哪块现建一块空的），全部算已加载；不存盘、不 tick */
final class LithoTestWorld extends World {
    private final Map<Long, Chunk> chunks = new HashMap<>();

    LithoTestWorld() {
        super(null, new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "litho-test"),
                new WorldProviderSurface(), new Profiler(), false);
        provider.setWorld(this);
        chunkProvider = createChunkProvider();
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return new IChunkProvider() {
            @Override
            public Chunk getLoadedChunk(int x, int z) {
                return provideChunk(x, z);
            }

            @Override
            public Chunk provideChunk(int x, int z) {
                return chunks.computeIfAbsent(ChunkPos.asLong(x, z), k -> {
                    Chunk c = new Chunk(LithoTestWorld.this, x, z);
                    c.markLoaded(true);
                    return c;
                });
            }

            @Override
            public boolean tick() {
                return false;
            }

            @Override
            public String makeString() {
                return "litho-test";
            }

            @Override
            public boolean isChunkGeneratedAt(int x, int z) {
                return true;
            }
        };
    }

    @Override
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        return true;
    }
}
