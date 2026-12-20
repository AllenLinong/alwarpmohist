package net.momirealms.craftengine.core.plugin.context;
import java.util.HashMap;
import java.util.Map;
public final class ContextHolder {
    public Map<String, Object> values;
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        public final Map<String, Object> values = new HashMap<>();
        public Builder withParameter(ContextKey key, Object value) { values.put(key.node(), value); return this; }
        public ContextHolder build() { ContextHolder holder = new ContextHolder(); holder.values = values; return holder; }
    }
}
