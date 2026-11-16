package faygolover.rpmedicine.medcard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import faygolover.rpmedicine.RpMedicine;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Файлы медкарт: {@code world/rpmedicine/cards/<uuid>.json}. Загрузка — по требованию, запись — в
 * отдельном потоке (п. 14 ТЗ второго этапа), атомарно через временный файл.
 */
public final class MedcardStore {
    private MedcardStore() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /** Потокобезопасная: выгрузку делает поток записи (см. {@link #forgetOffline}). */
    private static final Map<UUID, Medcard> CACHE = new ConcurrentHashMap<>();
    private static ExecutorService writer;

    private static Path dir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("rpmedicine").resolve("cards");
    }

    /** Карта персонажа (создаётся пустой, если её ещё нет). */
    public static synchronized Medcard get(MinecraftServer server, UUID uuid) {
        Medcard c = CACHE.get(uuid);
        if (c != null) return c;
        c = load(server, uuid);
        if (c == null) {
            c = new Medcard(uuid);
            c.created = System.currentTimeMillis();
        }
        c.fixNulls();
        c.ensureNumber();
        takePhoto(server, c);
        CACHE.put(uuid, c);
        return c;
    }

    /**
     * Запасное фото для карты — скин из профиля сервера, один раз, пока персонаж в сети. Главное фото — служба фото
     * RP Core (снимок скина с клиента, просит его сам Core): медкарта показывает его, а это — если его нет.
     */
    public static void takePhoto(MinecraftServer server, Medcard c) {
        var sp = server.getPlayerList().getPlayer(c.uuid);
        if (sp == null || c.photoTaken) return;
        var tex = sp.getGameProfile().getProperties().get("textures");
        c.photo = tex.isEmpty() ? "" : tex.iterator().next().getValue();
        c.photoTaken = true;
        save(server, c);
    }

    /**
     * Выход игрока: убрать из кэша его карту и карты всех, кого нет в сети (их открывали медики). Каждая правка карты
     * сразу записывается, поэтому кэш можно сбросить — но только после записей, которые ещё в очереди.
     */
    public static synchronized void forgetOffline(MinecraftServer server, UUID leaving) {
        List<UUID> gone = new ArrayList<>();
        for (UUID u : CACHE.keySet()) if (u.equals(leaving) || server.getPlayerList().getPlayer(u) == null) gone.add(u);
        if (gone.isEmpty()) return;
        if (writer == null) {
            gone.forEach(CACHE::remove);
            return;
        }
        // Без блокировки класса: shutdown() ждёт поток записи, держа её.
        writer.submit(() -> gone.forEach(CACHE::remove));
    }

    @Nullable
    private static Medcard load(MinecraftServer server, UUID uuid) {
        Path f = dir(server).resolve(uuid + ".json");
        if (!Files.exists(f)) return null;
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            Medcard c = GSON.fromJson(r, Medcard.class);
            if (c != null) {
                c.uuid = uuid;
                return c;
            }
        } catch (Exception e) {
            RpMedicine.LOGGER.error("RP Medicine: не прочитать медкарту {}: {}", f, e.getMessage());
        }
        keepBroken(f);
        return null;
    }

    /** Битую карту отложить рядом: следующая запись новой карты иначе затёрла бы её. */
    private static void keepBroken(Path f) {
        Path kept = f.resolveSibling(f.getFileName() + ".corrupt-" + System.currentTimeMillis());
        try {
            Files.move(f, kept);
            RpMedicine.LOGGER.error("RP Medicine: битая медкарта отложена: {}", kept);
        } catch (IOException e) {
            RpMedicine.LOGGER.error("RP Medicine: не отложить битую медкарту {}: {}", f, e.getMessage());
        }
    }

    /** Вайп персонажа: старая карта — в папку {@code archive} (после уже начатой записи), следующая будет пустой. */
    public static synchronized void archive(MinecraftServer server, UUID uuid) {
        CACHE.remove(uuid);
        Path d = dir(server);
        Runnable move = () -> {
            Path f = d.resolve(uuid + ".json");
            if (!Files.exists(f)) return;
            try {
                Path to = d.resolve("archive").resolve(uuid + "_" + System.currentTimeMillis() + ".json");
                Files.createDirectories(to.getParent());
                Files.move(f, to);
            } catch (IOException e) {
                RpMedicine.LOGGER.error("RP Medicine: не отправить медкарту {} в архив: {}", uuid, e.getMessage());
            }
        };
        if (writer != null) writer.submit(move);
        else move.run();
    }

    /** Сохранить карту в отдельном потоке. */
    public static synchronized void save(MinecraftServer server, Medcard c) {
        String json = GSON.toJson(c);
        Path d = dir(server);
        if (writer == null) writer = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "RP Medicine medcards");
            t.setDaemon(true);
            return t;
        });
        writer.submit(() -> {
            try {
                Files.createDirectories(d);
                Path tmp = d.resolve(c.uuid + ".json.tmp");
                try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                    w.write(json);
                }
                Files.move(tmp, d.resolve(c.uuid + ".json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                RpMedicine.LOGGER.error("RP Medicine: не записать медкарту {}: {}", c.uuid, e.getMessage());
            }
        });
    }

    /** Сервер остановлен: дописать очередь и забыть кэш. */
    public static synchronized void shutdown() {
        if (writer != null) {
            writer.shutdown();
            try {
                writer.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            writer = null;
        }
        CACHE.clear();
    }
}
