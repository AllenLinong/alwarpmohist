import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Keyed;
import org.bukkit.Registry;
import java.lang.reflect.Proxy;

public final class HeadRegistryAccess implements RegistryAccess {
    @Override public <T extends Keyed> Registry<T> getRegistry(Class<T> type) { return empty(); }
    @Override public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> key) { return empty(); }
    @SuppressWarnings("unchecked")
    private static <T extends Keyed> Registry<T> empty() {
        return (Registry<T>) Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[]{Registry.class},
                (proxy, method, arguments) -> null);
    }
}
