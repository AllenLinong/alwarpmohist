package com.alwarp.command;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class ServerMigrationConfirmationSmokeTest {
    public static void main(String[] args) {
        UUID currentToken = UUID.randomUUID();
        UUID oldToken = UUID.randomUUID();
        var preview = new ALwarpCommand.ServerMigrationPreview("server", "server1", 3, 0, currentToken);
        check(preview.clickCommand("confirm").equals("/alwarp mig server server1 confirm " + currentToken));
        check(preview.clickCommand("cancel").equals("/alwarp mig server server1 cancel " + currentToken));
        check(preview.matches("server", "server1", currentToken.toString(), 1));
        check(!preview.matches("server", "server1", oldToken.toString(), 1));
        check(!preview.matches("server", "server1", null, 1));
        check(!preview.matches("server", "server2", currentToken.toString(), 1));
        check(!preview.matches("server", "server1", currentToken.toString(), TimeUnit.SECONDS.toNanos(60)));
        var console = new ALwarpCommand.ServerMigrationPreview("server", "server1", 3, 0, null);
        check(console.matches("server", "server1", null, 1));
        check(!console.matches("server", "server1", currentToken.toString(), 1));
        var ids = java.util.Arrays.asList("server1", "server", "SERVER", "events", "bad id", null);
        check(ALwarpCommand.completeMigrationIds(ids, null, "SER").equals(java.util.List.of("server1", "server")));
        check(ALwarpCommand.completeMigrationIds(ids, "server", "").equals(java.util.List.of("server1", "events")));
        var chinese = new ALwarpCommand.ServerMigrationPreview("生存服-A", "新区", 3, 0, currentToken);
        check(chinese.clickCommand("confirm").equals("/alwarp mig 生存服-A 新区 confirm " + currentToken));
        check(chinese.clickCommand("cancel").equals("/alwarp mig 生存服-A 新区 cancel " + currentToken));
        check(chinese.matches("生存服-A", "新区", currentToken.toString(), 1));
        check(!chinese.matches("生存服-A", "新区2", currentToken.toString(), 1));
        var chineseIds = java.util.List.of("生存服-A", "生存服-a", "生存服-B", "新区", "生存 服");
        check(ALwarpCommand.completeMigrationIds(chineseIds, null, "生存").equals(java.util.List.of("生存服-A", "生存服-B")));
        check(ALwarpCommand.completeMigrationIds(chineseIds, "生存服-a", "生存").equals(java.util.List.of("生存服-B")));
        System.out.println("Server migration chat buttons, preview matching and ID completion passed");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Unexpected confirmation behavior");
    }
}
