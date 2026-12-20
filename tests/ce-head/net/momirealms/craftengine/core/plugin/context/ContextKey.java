package net.momirealms.craftengine.core.plugin.context;
public record ContextKey(String node) {
    public static ContextKey chain(String node) { return new ContextKey(node); }
    public static ContextKey direct(String node) { return new ContextKey(node); }
}
