const model = "jrm:jnr_101_kansai/gangway";
const modelId = String(train.model_id);
const coupledModelId = String(train.rear_coupled_model_id);
const coupledEnd = String(train.rear_coupled_end);
const canConnect = (coupledModelId === "jrm:jnr_101_car" || coupledModelId === "jrm:jnr_101_motor_car") && coupledEnd === "rear";
const connected = canConnect && renderCoupledObj("gangway_rear", model, "rear", 0, 0.75, 9.75, true);
if (!connected && modelId === "jrm:jnr_101_car") {
    renderObj("gangway_rear", model, 0, 0.75, 9.75, 0, 0, 0);
}
