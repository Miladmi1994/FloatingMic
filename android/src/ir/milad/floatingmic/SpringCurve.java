package ir.milad.floatingmic;

/**
 * A real damped-spring step response, used as an animation interpolator:
 * value(0) = 0, it rises fast, overshoots a few percent, settles, and
 * value(1) = 1 exactly. This is the motion Material You / Pixel UI uses
 * (spring-based, not a fixed easing curve), so movement feels physical
 * instead of mechanical.
 *
 * Pure math, no Android imports: unit-testable on the JVM. Android code
 * wraps it as {@code t -> curve.value(t)} wherever an Interpolator fits.
 * Animations using it are short (300–450 ms) and interaction-only, so
 * the idle battery contract is untouched.
 */
final class SpringCurve {

    /** Gentle overshoot (~4%): segmented indicator, card selection. */
    static final SpringCurve SOFT = new SpringCurve(0.78f, 13f);
    /** Livelier overshoot (~8%): the floating tab expanding/collapsing. */
    static final SpringCurve LIVELY = new SpringCurve(0.66f, 13f);
    /** No overshoot, still spring-shaped: press release, fades. */
    static final SpringCurve SETTLE = new SpringCurve(1.0f, 11f);

    private final float zeta;  // damping ratio: <1 underdamped (overshoot)
    private final float omega; // natural frequency over normalized time

    SpringCurve(float zeta, float omega) {
        this.zeta = zeta;
        this.omega = omega;
    }

    /** Spring position at normalized time t (0..1). */
    float value(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        if (zeta >= 1f) {
            // Critically damped: 1 - e^(-wt) (1 + wt)
            double wt = omega * t;
            return (float) (1.0 - Math.exp(-wt) * (1.0 + wt));
        }
        double wd = omega * Math.sqrt(1.0 - zeta * zeta);
        double envelope = Math.exp(-zeta * omega * t);
        double phase = wd * t;
        double v = 1.0 - envelope * (Math.cos(phase)
                + (zeta / Math.sqrt(1.0 - zeta * zeta)) * Math.sin(phase));
        return (float) v;
    }
}
