const model = "jrm:jnr_101_kansai/gangway";
const modelId = String(train.model_id);

function isCab(modelId) {
    return modelId.startsWith("jrm:jnr_101_kumoha_");
}

function renderGangway(end, folded) {
    const front = end === "front";
    const coupledModelId = String(front ? train.front_coupled_model_id : train.rear_coupled_model_id);
    const coupledEnd = String(front ? train.front_coupled_end : train.rear_coupled_end);
    const canConnect = (isCab(coupledModelId) || coupledModelId.startsWith("jrm:jnr_101_moha_") || coupledModelId.startsWith("jrm:jnr_101_saha_")) && !(isCab(coupledModelId) && coupledEnd === "front");
    if (canConnect && renderCoupledObj("gangway_" + end, model, end, 0, 0.75, 9.75, true)) {
        return;
    }

    if (folded) {
        renderObj("gangway_" + end, model, 0, 0.75, front ? -9.75 : 9.75, 0, front ? 180 : 0, 0);
    }
}

if (!isCab(modelId)) {
    renderGangway("front", true);
}
renderGangway("rear", modelId === "jrm:jnr_101_kumoha_101");
