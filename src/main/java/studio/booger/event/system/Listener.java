package studio.booger.event.system;

import studio.booger.features.modules.Module;
import tech.Oa7hTeam.obfuscate.mark.Oa7hNoFlow;
import tech.Oa7hTeam.obfuscate.mark.Oa7hNoReferences;

import java.lang.invoke.*;
import java.lang.reflect.Method;
import java.util.function.Consumer;

@Oa7hNoFlow
@Oa7hNoReferences
public record Listener(Object host, int priority, Consumer<Object> consumer) {

    public static Listener of(Object host, int priority, Method method) {
        return new Listener(host, priority, buildLambdaMetafactory(host, method));
    }

    public void invoke(Object event) {
        consumer.accept(event);
    }

    public Object getHost() {
        return host;
    }

    @SuppressWarnings("unchecked")
    private static Consumer<Object> buildLambdaMetafactory(Object host, Method method) {
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(host.getClass(), MethodHandles.lookup());
            CallSite site = LambdaMetafactory.metafactory(
                    lookup,
                    "accept",
                    MethodType.methodType(Consumer.class, host.getClass()),
                    MethodType.methodType(void.class, Object.class),
                    lookup.unreflect(method),
                    MethodType.methodType(void.class, method.getParameterTypes()[0])
            );
            MethodHandle target = site.getTarget();
            return (Consumer<Object>) (target.invoke(host));
        } catch (Throwable e) {
            throw new RuntimeException("Failed to build lambda from %s method".formatted(method.getName()), e);
        }
    }
}
