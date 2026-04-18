(function () {
  const root = document.getElementById("root");

  function send(command, payload) {
    if (window.marimoBridge) {
      window.marimoBridge(JSON.stringify({ command, payload }));
    }
  }

  window.renderMarimoOutput = function renderMarimoOutput(payload) {
    root.textContent = "";
    const pre = document.createElement("pre");
    pre.textContent = typeof payload === "string" ? payload : JSON.stringify(payload, null, 2);
    root.appendChild(pre);
  };

  window.marimoUpdateUiElement = function marimoUpdateUiElement(payload) {
    send("update-ui-element", payload);
  };
  window.marimoSetModelValue = function marimoSetModelValue(payload) {
    send("set-model-value", payload);
  };
  window.marimoInvokeFunction = function marimoInvokeFunction(payload) {
    send("invoke-function", payload);
  };
  window.marimoNavigateToCell = function marimoNavigateToCell(payload) {
    send("navigate-to-cell", payload);
  };
}());
