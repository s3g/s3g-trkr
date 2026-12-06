"use strict";

const pairing = document.querySelector("#pair");
const transfers = document.querySelector("#transfers");
const status = document.querySelector("#status");
const upload = document.querySelector("#upload");
const fileInput = document.querySelector("#files");
const folderInput = document.querySelector("#folder");
const chooseFiles = document.querySelector("#choose-files");
const chooseFolder = document.querySelector("#choose-folder");
const send = document.querySelector("#send");
const selection = document.querySelector("#selection");
const issues = document.querySelector("#issues");
let selected = [], skipped = 0;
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
    const failure = new Error(await response.text() || "Transfer failed.");
    failure.status = response.status;
    throw failure;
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

function updateSelection() {
  send.disabled = !selected.length;
  send.textContent = selected.length > 1 ? "Send " + selected.length + " files" : "Send";
  selection.textContent = selected.length === 1 ? selected[0].path
    : selected.length ? selected.length + " files selected" : ".trkr, .trkrpack, .xlsx, and .wav";
}

function select(input, otherInput) {
  otherInput.value = "";
  selected = [];
  issues.replaceChildren();
  issues.hidden = true;
  for (const file of input.files) {
    if (!/\.(trkr|trkrpack|xlsx|wav)$/i.test(file.name)) continue;
    const path = file.webkitRelativePath || file.name;
    selected.push({ file, path, id: crypto.randomUUID() });
  }
  updateSelection();
  skipped = input.files.length - selected.length;
  if (!selected.length) notice("No supported files in this selection.", true);
  else notice(skipped ? "Skipped " + skipped + " unsupported " + (skipped === 1 ? "file." : "files.") : "");
}

chooseFiles.addEventListener("click", () => fileInput.click());
chooseFolder.hidden = !("webkitdirectory" in folderInput);
chooseFolder.addEventListener("click", () => folderInput.click());
fileInput.addEventListener("change", () => select(fileInput, folderInput));
folderInput.addEventListener("change", () => select(folderInput, fileInput));

upload.addEventListener("submit", async event => {
  event.preventDefault();
  if (send.disabled) return;
  send.disabled = chooseFiles.disabled = chooseFolder.disabled = true;
  issues.replaceChildren();
  issues.hidden = true;
  let sent = 0, failed = 0, next = 0;
  let paused = "";
  try {
    for (; next < selected.length; ++next) {
      const { file, path, id } = selected[next];
      const folder = path.slice(0, Math.max(0, path.lastIndexOf("/")));
      notice("Sending " + (next + 1) + " of " + selected.length + " · " + path);
      try {
        await request("/upload", {
          method: "POST",
          headers: {
            "X-TRKR-Name": encodeURIComponent(file.name),
            "X-TRKR-Folder": encodeURIComponent(folder),
            "X-TRKR-Upload-ID": id
          },
          body: file
        });
        ++sent;
      } catch (failure) {
        if (failure instanceof TypeError || [401, 409, 500, 507].includes(failure.status)) {
          paused = failure instanceof TypeError ? "Check sharing on the Thor and reconnect." : failure.message;
          break;
        }
        const issue = document.createElement("li");
        issue.textContent = path + " · " + failure.message;
        issues.append(issue);
        ++failed;
      }
    }
  } finally {
    selected = selected.slice(next);
    if (!selected.length) {
      fileInput.value = "";
      folderInput.value = "";
    }
    chooseFiles.disabled = chooseFolder.disabled = false;
    updateSelection();
    issues.hidden = !failed;
  }
  let message = sent + (sent === 1 ? " file ready" : " files ready") + " in Received files on the Thor.";
  if (skipped) message += " " + skipped + " unsupported " + (skipped === 1 ? "file skipped." : "files skipped.");
  if (failed) message += " " + failed + " could not be sent.";
  if (paused) message += " " + selected.length + " still queued. " + paused;
  notice(message, Boolean(failed || paused));
});

if (token) {
  request("/session").then(() => paired(token)).catch(failure => notice(failure.message, true));
}
