package org.immersiveportals.verification;

import qouteall.imm_ptl.core.teleportation.PassengerTree;

import java.util.ArrayList;
import java.util.List;

/** No-game regression for the transfer plan shared by mounted and ordinary crossings. */
public final class MountedTransferCheck {
    private static int assertions;

    private static final class Member {
        final String name;
        final List<Member> passengers;

        Member(String name, Member... seats) {
            this.name = name;
            passengers = new ArrayList<>(List.of(seats));
        }
    }

    public static void main(String[] args) {
        Member driver = new Member("driver");
        Member second = new Member("second player");
        Member boat = new Member("boat", driver, second);
        Member child = new Member("nested passenger");
        Member other = new Member("other mount", child);
        Member root = new Member("root", boat, other);
        List<Member> source = List.of(root, boat, driver, second, other, child);

        PassengerTree<Member> tree = PassengerTree.capture(root, member -> member.passengers);
        expect(tree.members().toList().equals(source), "missing member or wrong traversal order");
        for (Member denied : source) {
            expect(!tree.members().allMatch(member -> member != denied), "missed veto for " + denied.name);
        }

        // A late preparation error must leave every original seat intact.
        try {
            tree.map(member -> {
                if (member == child) throw new IllegalStateException("cannot recreate");
                return new Member(member.name);
            });
            throw new AssertionError("late failure yielded a partial plan");
        }
        catch (IllegalStateException expected) {
            expect(root.passengers.equals(List.of(boat, other)) && other.passengers.equals(List.of(child))
                && boat.passengers.equals(List.of(driver, second)), "preparation changed the live tree");
        }

        PassengerTree<Member> plan = tree.map(member ->
            member == driver || member == second ? member : new Member(member.name));
        source.forEach(member -> member.passengers.clear());
        plan.forEachVehicle((mount, seats) -> mount.passengers.addAll(seats));
        Member destination = plan.member();
        Member newBoat = destination.passengers.getFirst();
        expect(destination != root && newBoat != boat, "source entity reused as replacement");
        expect(newBoat.passengers.equals(List.of(driver, second)), "driver and second player swapped");
        expect(destination.passengers.getLast().passengers.getFirst().name.equals(child.name),
            "lost nested passenger on the other branch");
        List<String> seats = new ArrayList<>();
        plan.forEachSeat((mount, rider) -> {
            expect(mount.passengers.contains(rider), "positioned a passenger before restoring its seat");
            seats.add(mount.name + "/" + rider.name);
        });
        expect(seats.equals(List.of("root/boat", "boat/driver", "boat/second player", "root/other mount",
            "other mount/nested passenger")), "positioning did not proceed from root to leaves");
        List<String> callbacks = new ArrayList<>();
        plan.members().forEach(member -> {
            callbacks.add(member.name);
            member.passengers.clear();
        });
        expect(callbacks.equals(source.stream().map(member -> member.name).toList()),
            "a dismounting callback skipped or replayed another member");
        System.out.println("Mounted transfer verification passed: " + assertions + " assertions");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions++;
    }
}
