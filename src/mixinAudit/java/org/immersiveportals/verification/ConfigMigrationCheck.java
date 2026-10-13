package org.immersiveportals.verification;

import qouteall.imm_ptl.core.IPModMain;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigMigrationCheck {
    public static void main(String[] arguments) throws Exception {
        Path directory = Files.createTempDirectory("immptl-config-migration-");
        Path legacy = directory.resolve("immersive_portals_fabric.json");
        Path current = directory.resolve("immersive_portals.json");
        try {
            Files.writeString(legacy, "legacy options");
            Files.writeString(current, "current options");
            IPModMain.migrateLegacyConfig(directory);
            expect(Files.readString(current).equals("current options"), "current config was overwritten");
            expect(Files.readString(legacy).equals("legacy options"), "legacy backup was removed");
            Files.delete(current);
            IPModMain.migrateLegacyConfig(directory);
            expect(Files.readString(current).equals("legacy options"), "legacy-only config did not migrate");
            expect(!Files.exists(legacy), "migration left two authoritative configs");
            IPModMain.migrateLegacyConfig(directory);
            expect(Files.readString(current).equals("legacy options"), "repeat migration changed current config");
            Files.delete(current);
            IPModMain.migrateLegacyConfig(directory);
            expect(!Files.exists(current), "empty config directory created a config");
            System.out.println("Config migration verification passed: 6 assertions");
        }
        finally {
            Files.deleteIfExists(legacy);
            Files.deleteIfExists(current);
            Files.delete(directory);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
