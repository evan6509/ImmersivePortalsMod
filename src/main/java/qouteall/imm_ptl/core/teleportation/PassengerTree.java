package qouteall.imm_ptl.core.teleportation;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;

/** Ordered snapshot. Detaching a rider changes the live passenger list and can change the driver. */
public record PassengerTree<T>(T member, List<PassengerTree<T>> passengers) {
    public static <T> PassengerTree<T> capture(T root, Function<T, List<T>> children) {
        return new PassengerTree<>(root, children.apply(root).stream()
            .map(child -> capture(child, children)).toList());
    }

    public Stream<T> members() {
        return Stream.concat(Stream.of(member), passengers.stream().flatMap(PassengerTree::members));
    }

    public <R> PassengerTree<R> map(Function<T, R> mapper) {
        return new PassengerTree<>(mapper.apply(member), passengers.stream()
            .map(child -> child.map(mapper)).toList());
    }

    public void forEachVehicle(BiConsumer<T, List<T>> action) {
        if (!passengers.isEmpty()) {
            action.accept(member, passengers.stream().map(PassengerTree::member).toList());
            passengers.forEach(child -> child.forEachVehicle(action));
        }
    }

    /** Process each vehicle after its own seat is restored, in the original order. */
    public void forEachSeat(BiConsumer<T, T> action) {
        for (PassengerTree<T> child : passengers) {
            action.accept(member, child.member);
            child.forEachSeat(action);
        }
    }
}
