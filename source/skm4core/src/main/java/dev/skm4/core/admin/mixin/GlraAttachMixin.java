package dev.skm4.core.admin.mixin;

import dev.skm4.core.SKM4Core;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

/**
 * GLRA 1.0.0 (GriefLogger rollback) reads GriefLogger's tables from its own SQLite file by default, but GriefLogger writes them
 * to "database.db" in the server folder, so every rollback found nothing. Pointing GLRA at database.db does not work either:
 * GriefLogger keeps that file locked in an open transaction, and GLRA's table setup fails with SQLITE_BUSY at start.
 *
 * <p>So GLRA keeps its own file for its own tables, and each of its connections gets GriefLogger's file attached, read only.
 * SQLite looks up a table name without a schema in the main file first, then in attached files, so GLRA's "blocks",
 * "containers", "users", "levels" and "materials" come from GriefLogger while its writes stay in its own file.
 */
@Mixin(targets = "eu.pankraz01.glra.database.DBConnection", remap = false)
public abstract class GlraAttachMixin {
    @Inject(method = "getSqliteConnection", at = @At("RETURN"), remap = false)
    private static void skm4core$attachGriefLogger(CallbackInfoReturnable<Connection> cir) {
        Connection c = cir.getReturnValue();
        Path gl = Path.of("database.db").toAbsolutePath();
        if (c == null || !Files.exists(gl)) return;
        String path = gl.toString().replace('\\', '/').replace("'", "''");
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA busy_timeout = 5000");
            try {
                st.execute("ATTACH DATABASE 'file:" + path + "?mode=ro' AS grieflogger"); // read only, needs URI file names
            } catch (Exception uriOff) {
                st.execute("ATTACH DATABASE '" + path + "' AS grieflogger");
            }
        } catch (Exception e) {
            SKM4Core.LOG.warn("[SKM4 admin] Could not attach GriefLogger's database to the rollback add-on: {}", e.toString());
        }
    }
}
