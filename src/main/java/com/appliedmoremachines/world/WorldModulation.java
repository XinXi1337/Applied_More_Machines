package com.appliedmoremachines.world;

import com.appliedmoremachines.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class WorldModulation extends SavedData {
    private static final Factory<WorldModulation> FACTORY = new Factory<>(WorldModulation::new, WorldModulation::load);
    private static final long DAY_LENGTH = 24000L;

    public enum Mode {
        RAIN("rain", Biome.Precipitation.RAIN, false, -1),
        THUNDER("thunder", Biome.Precipitation.RAIN, true, -1),
        SNOW("snow", Biome.Precipitation.SNOW, false, -1),
        CLEAR("clear", Biome.Precipitation.NONE, false, -1),
        NOON("noon", null, false, 6000),
        MIDNIGHT("midnight", null, false, 18000);

        private static final Mode[] OPTIONS = values();
        public final String name;
        public final Biome.Precipitation precipitation;
        private final boolean thunder;
        private final int time;

        Mode(String name, Biome.Precipitation precipitation, boolean thunder, int time) {
            this.name = name;
            this.precipitation = precipitation;
            this.thunder = thunder;
            this.time = time;
        }
        public static Mode byButton(int id) { return id >= 0 && id < OPTIONS.length ? OPTIONS[id] : null; }
        private static Mode read(String id, boolean weather) {
            for (var option : OPTIONS) if (id.equals(option.name) && weather == (option.precipitation != null)) return option;
            return null;
        }
    }

    private Mode weather;
    private Mode time;

    public static WorldModulation get(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD || ModBlocks.AE_WORLD_MODULATION == null) return null;
        return level.getDataStorage().computeIfAbsent(FACTORY, "ae2mm_world_modulation");
    }

    private static WorldModulation load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new WorldModulation();
        data.weather = Mode.read(tag.getString("Weather"), true);
        data.time = Mode.read(tag.getString("Time"), false);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (weather != null) tag.putString("Weather", weather.name);
        if (time != null) tag.putString("Time", time.name);
        return tag;
    }

    public int selection() { return flag(weather) | flag(time); }
    private static int flag(Mode mode) { return mode == null ? 0 : 1 << mode.ordinal(); }

    public void toggle(ServerLevel level, Mode mode) {
        if (mode.precipitation != null) {
            weather = weather == mode ? null : mode;
            setDirty();
            enforceWeather(level);
            PacketDistributor.sendToPlayersInDimension(level, weatherPacket());
        } else {
            time = time == mode ? null : mode;
            setDirty();
            enforceTime(level);
            level.getServer().getPlayerList().broadcastAll(timePacket(level), level.dimension());
        }
    }

    public void enforceWeather(ServerLevel level) {
        if (weather == null || !(level.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData data)) return;
        boolean rain = weather.precipitation != Biome.Precipitation.NONE;
        if (data.isRaining() != rain || data.isThundering() != weather.thunder)
            level.setWeatherParameters(0, 0, rain, weather.thunder);
    }

    public void enforceTime(ServerLevel level) {
        if (time == null) return;
        long current = level.getDayTime();
        long target = fixedTime(current, time);
        if (target != current) level.setDayTime(target);
        if (level.getDayTimeFraction() != 0) level.setDayTimeFraction(0);
    }

    static long fixedTime(long current, Mode time) { return current - Math.floorMod(current, DAY_LENGTH) + time.time; }

    public static boolean locks(ServerLevel level, GameRules.Key<GameRules.BooleanValue> key) {
        if (key != GameRules.RULE_DAYLIGHT && key != GameRules.RULE_WEATHER_CYCLE) return false;
        var data = get(level);
        return data != null && (key == GameRules.RULE_DAYLIGHT ? data.time != null : data.weather != null);
    }

    public static Biome.Precipitation precipitation(ServerLevel level) {
        var data = get(level);
        return data == null || data.weather == null ? null : data.weather.precipitation;
    }

    private WorldModulationPacket weatherPacket() {
        return new WorldModulationPacket(weather == null ? -1 : weather.ordinal());
    }

    private ClientboundSetTimePacket timePacket(ServerLevel level) {
        boolean daylight = time == null && level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        return new ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(), daylight);
    }

    public static void joined(PlayerEvent.PlayerLoggedInEvent event) { sync(event); }
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event); }
    private static void sync(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        var data = get(level);
        if (data == null) return;
        PacketDistributor.sendToPlayer(player, data.weatherPacket());
        if (data.time != null) {
            data.enforceTime(level);
            player.connection.send(data.timePacket(level));
        }
    }
}
