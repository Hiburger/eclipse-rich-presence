package com.gabriel.eclipse.discordpresence;

public final class TestPresence {
    public static void main(String[] args) throws Exception {
        DiscordIpcClient client = new DiscordIpcClient();
        client.start();
        long start = System.currentTimeMillis() / 1000;
        client.offer(new Activity("Editing Test.java", "Working on eclipse-discord-presence", "java", "Java", start));
        Thread.sleep(10_000);
        client.offer(new Activity("Editing README.md", "Working on eclipse-discord-presence", "markdown", "Markdown", start));
        Thread.sleep(8_000);
        client.stop();
    }
}
