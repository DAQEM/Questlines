package com.daqem.questlines.support;

import com.daqem.knot.Services;
import com.daqem.knot.api.world.entity.player.FakePlayerService;
import com.daqem.knot.api.world.item.ItemTransferService;
import com.daqem.knot.networking.NetworkingService;
import com.daqem.knot.permissions.PermissionsService;
import com.daqem.knot.registry.RegistryService;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stand-in for the loader's Knot services in unit tests, so classes that touch {@code Knot} (the mod's {@code
 * Questlines.API} id helper, packet types, command builders) can load without Fabric or NeoForge. Every service is
 * inert: nothing is sent and every permission check fails. Packet registrations are only recorded, in
 * {@link #SERVERBOUND} and {@link #CLIENTBOUND}. Loaded through {@code META-INF/services/com.daqem.knot.Services} in
 * the test resources.
 */
public final class TestKnotServices implements Services {

    /** Packet types registered as serverbound, with their stream codecs, in registration order. */
    public static final Map<CustomPacketPayload.Type<?>, StreamCodec<?, ?>> SERVERBOUND = new LinkedHashMap<>();
    /** Packet types registered as clientbound, with their stream codecs, in registration order. */
    public static final Map<CustomPacketPayload.Type<?>, StreamCodec<?, ?>> CLIENTBOUND = new LinkedHashMap<>();

    @Override
    public NetworkingService getNetworking() {
        NetworkingService inert = inert(NetworkingService.class);
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "registerServerbound" -> SERVERBOUND.put((CustomPacketPayload.Type<?>) args[0], (StreamCodec<?, ?>) args[1]);
                case "registerClientbound" -> CLIENTBOUND.put((CustomPacketPayload.Type<?>) args[0], (StreamCodec<?, ?>) args[1]);
                default -> {
                    return method.invoke(inert, args);
                }
            }
            return null;
        };
        return NetworkingService.class.cast(Proxy.newProxyInstance(NetworkingService.class.getClassLoader(),
                new Class<?>[]{NetworkingService.class}, handler));
    }

    @Override
    public RegistryService getRegistry() {
        return inert(RegistryService.class);
    }

    @Override
    public PermissionsService getPermissions() {
        return inert(PermissionsService.class);
    }

    @Override
    public FakePlayerService getFakePlayer() {
        return inert(FakePlayerService.class);
    }

    @Override
    public ItemTransferService getItemTransfer() {
        return inert(ItemTransferService.class);
    }

    /**
     * A proxy that runs the interface's default methods and answers everything else with an inert value: another inert
     * proxy for interface types, {@code false}/0 for primitives and {@code null} otherwise.
     */
    static <T> T inert(Class<T> type) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return objectMethod(proxy, method, args, type);
            }
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            return inertValue(method.getReturnType());
        };
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args, Class<?> type) {
        return switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            default -> "Inert" + type.getSimpleName();
        };
    }

    private static Object inertValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == void.class) {
            return null;
        }
        if (type.isPrimitive()) {
            return type == long.class ? 0L : type == float.class ? 0f : type == double.class ? 0d
                    : type == char.class ? (char) 0 : type == byte.class ? (byte) 0 : type == short.class ? (short) 0 : 0;
        }
        return type.isInterface() ? inert(type) : null;
    }
}
