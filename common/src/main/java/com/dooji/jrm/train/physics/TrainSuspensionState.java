package com.dooji.jrm.train.physics;

public class TrainSuspensionState {
    private double displacement;
    private double velocity;
    private double previousDisplacement;

    public void tick(double targetDisplacement, double omega, double zeta, double deltaTimeSeconds) {
        previousDisplacement = displacement;
        double acceleration = (omega * omega) * (targetDisplacement - displacement) - 2.0 * zeta * omega * velocity;

        velocity += acceleration * deltaTimeSeconds;
        displacement += velocity * deltaTimeSeconds;
    }

    public void reset() {
        displacement = 0;
        velocity = 0;
        previousDisplacement = 0;
    }

    public double displacement() {
        return displacement;
    }

    public double velocity() {
        return velocity;
    }

    public double previousDisplacement() {
        return previousDisplacement;
    }

    public void setDisplacement(double displacement) {
        this.displacement = displacement;
    }

    public void setVelocity(double velocity) {
        this.velocity = velocity;
    }
}
