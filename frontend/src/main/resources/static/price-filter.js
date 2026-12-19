// Progressive enhancement: the number fields still submit the price filter without JavaScript.
document.querySelectorAll("[data-price-filter]").forEach((filter) => {
  const minimum = filter.querySelector("[name=min_price]");
  const maximum = filter.querySelector("[name=max_price]");
  const popover = filter.querySelector(".price-popover");
  const track = filter.querySelector(".price-slider");
  const lower = track.querySelector("[data-price-min]");
  const upper = track.querySelector("[data-price-max]");
  const step = Number(lower.step);
  const catalogCeiling = Number(upper.max);
  const currency = new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND" });
  let ceiling = catalogCeiling;

  function amount(field, fallback) {
    return field.value === "" || !Number.isFinite(field.valueAsNumber)
      ? fallback : field.valueAsNumber;
  }

  function update() {
    const min = amount(minimum, 0);
    const max = amount(maximum, Math.max(ceiling, min));
    ceiling = Math.max(catalogCeiling, Math.ceil(Math.max(min, max) / step) * step);
    lower.max = upper.max = String(ceiling);
    lower.value = String(Math.min(min, max));
    upper.value = String(Math.max(min, max));
    track.style.setProperty("--price-min", (Number(lower.value) / ceiling * 100) + "%");
    track.style.setProperty("--price-max", (Number(upper.value) / ceiling * 100) + "%");
    lower.setAttribute("aria-valuetext", currency.format(Number(lower.value)));
    upper.setAttribute("aria-valuetext", currency.format(Number(upper.value)));
    // When both handles meet at the right edge, keep the minimum handle reachable.
    lower.style.zIndex = Number(lower.value) === ceiling ? "2" : "1";
    upper.style.zIndex = "1";
    maximum.setCustomValidity(min > max ? "Maximum price must be at least the minimum price." : "");
  }

  function move(handle) {
    if (handle === lower) {
      const min = Math.min(lower.valueAsNumber, amount(maximum, ceiling));
      minimum.value = min === 0 ? "" : String(min);
    } else {
      const max = Math.max(upper.valueAsNumber, amount(minimum, 0));
      maximum.value = max === ceiling ? "" : String(max);
    }
    update();
  }

  lower.addEventListener("input", () => move(lower));
  upper.addEventListener("input", () => move(upper));
  minimum.addEventListener("input", update);
  maximum.addEventListener("input", update);
  track.addEventListener("pointerdown", (event) => {
    if (event.target !== track) return;
    const bounds = track.getBoundingClientRect();
    const ratio = (event.clientX - bounds.left - 9) / Math.max(1, bounds.width - 18);
    const value = Math.round(Math.max(0, Math.min(1, ratio)) * ceiling / step) * step;
    const lowerDistance = Math.abs(value - lower.valueAsNumber);
    const upperDistance = Math.abs(value - upper.valueAsNumber);
    const handle = lowerDistance < upperDistance ||
      (lowerDistance === upperDistance && value < lower.valueAsNumber) ? lower : upper;
    handle.focus();
    handle.value = String(value);
    move(handle);
  });
  function openSlider() {
    popover.hidden = false;
  }

  function closeSlider() {
    popover.hidden = true;
  }

  for (const field of [minimum, maximum]) {
    field.addEventListener("focus", openSlider);
    field.addEventListener("click", openSlider);
  }
  document.addEventListener("pointerdown", (event) => {
    if (!filter.contains(event.target)) closeSlider();
  });
  filter.addEventListener("focusout", (event) => {
    if (event.relatedTarget && !filter.contains(event.relatedTarget)) closeSlider();
  });
  filter.addEventListener("keydown", (event) => {
    if (event.key !== "Escape" || popover.hidden) return;
    event.preventDefault();
    if (document.activeElement === lower) minimum.focus();
    if (document.activeElement === upper) maximum.focus();
    closeSlider();
  });

  update();
});
