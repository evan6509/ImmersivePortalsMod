package qouteall.imm_ptl.core.ducks;

/** Mirror policy captured with a view's extracted level state. */
public interface IEMirrorRenderingState {
    boolean ip_isOddMirrorView();

    void ip_setOddMirrorView(boolean oddMirrorView);
}
