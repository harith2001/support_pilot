let token = "";

export function getToken() {
  return token;
}

export function setToken(value) {
  token = typeof value === "string" ? value : "";
}
