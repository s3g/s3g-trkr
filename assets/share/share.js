"use strict";

const pairing = document.querySelector("#pair");
const transfers = document.querySelector("#transfers");
const status = document.querySelector("#status");
const upload = document.querySelector("#upload");
const fileInput = document.querySelector("#file");
let token = sessionStorage.getItem("trkr-usb") || "";

function notice(message, failure = false) {
  status.textContent = message;
  status.classList.toggle("error", failure);
}

function paired(value) {
  token = value;
  if (token) sessionStorage.setItem("trkr-usb", token);
  else sessionStorage.removeItem("trkr-usb");
  pairing.hidden = Boolean(token);
  transfers.hidden = !token;
}

async function request(path, options = {}) {
  const headers = new Headers(options.headers);
  if (token) headers.set("X-TRKR-Token", token);
  const response = await fetch(path, { ...options, headers });
  if (!response.ok) {
    if (response.status === 401) paired("");
    throw new Error(await response.text() || "Transfer failed.");
  }
  return response;
}

async function perform(button, pending, operation) {
  button.disabled = true;
  notice(pending);
  try {
    await operation();
  } catch (failure) {
    notice(failure instanceof TypeError ? "USB connection lost. Check sharing on the Thor and reconnect." : failure.message, true);
  } finally {
    button.disabled = false;
  }
}

pairing.addEventListener("submit", event => {
  event.preventDefault();
  const code = document.querySelector("#code");
  perform(event.submitter, "Pairing…", async () => {
    const response = await request("/pair", { method: "POST", headers: { "X-TRKR-Code": code.value } });
    paired(await response.text());
    code.value = "";
    notice("Paired with TRKR.");
  });
});

for (const button of document.querySelectorAll("[data-file]")) {
  const name = button.dataset.file;
  button.addEventListener("click", () => perform(button, "Preparing " + name + "…", async () => {
    const response = await request("/download/" + name);
    const href = URL.createObjectURL(await response.blob());
    const link = document.createElement("a");
    link.href = href;
    link.download = name;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(href), 1000);
    notice("Downloaded " + name + ".");
  }));
}

upload.addEventListener("submit", event => {
  event.preventDefault();
  const file = fileInput.files[0];
  if (!file) return;
  perform(event.submitter, "Sending " + file.name + "…", async () => {
    await request("/upload", {
      method: "POST",
      headers: { "X-TRKR-Name": encodeURIComponent(file.name) },
      body: file
    });
    fileInput.value = "";
    notice(file.name + " is ready in Received files on the Thor.");
  });
});

if (token) {
  request("/session").then(() => paired(token)).catch(failure => notice(failure.message, true));
}
