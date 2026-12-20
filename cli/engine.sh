#!/usr/bin/env bash

check_environment() {
  step "Checking local environment"
  local failed=0

  if command -v java >/dev/null 2>&1; then
    local version
    version=$(java -version 2>&1 | awk -F '"' '/version/ {print $2; exit}')
    local major=${version%%.*}
    if [[ "$version" == 1.* ]]; then major=$(echo "$version" | cut -d. -f2); fi
    if [[ "$major" =~ ^[0-9]+$ ]] && (( major >= 17 )); then
      success "Java $version"
    else
      error "Java 17+ required (detected: ${version:-unknown})"; failed=1
    fi
  else
    error "Java not found"; failed=1
  fi

  require_command mvn "Maven" || failed=1
  require_command git "Git" || failed=1
  require_command curl "curl" || failed=1
  require_command jq "jq" || failed=1

  if [[ -n "${QAGENT_OPENAI_APIKEY:-}" ]]; then
    success "Groq API key found in environment"
  elif [[ -f "$QAGENT_ROOT/qagent-secrets.properties" ]] && grep -Eq '^[[:space:]]*qagent\.openai\.api-key[[:space:]]*=[[:space:]]*[^[:space:]]+' "$QAGENT_ROOT/qagent-secrets.properties"; then
    success "Groq API key found in qagent-secrets.properties"
  else
    error "Groq API key missing. Set QAGENT_OPENAI_APIKEY or create qagent-secrets.properties."
    failed=1
  fi

  if (( failed )); then
    return 1
  fi
  success "Environment is ready"
}

ensure_engine() {
  if api_ready; then
    success "QAgent API already responds at $QAGENT_API_URL"
    return 0
  fi

  step "Building QAgent (if needed)"
  local jar="$QAGENT_ROOT/target/qagent-1.0.0.jar"
  if [[ ! -f "$jar" ]]; then
    (cd "$QAGENT_ROOT" && mvn -q -DskipTests package) || {
      error "Maven build failed. Run: cd '$QAGENT_ROOT' && mvn package -DskipTests"
      return 1
    }
  fi
  success "Application JAR is ready"

  step "Starting Spring Boot with profile '$QAGENT_PROFILE'"
  if [[ "$QAGENT_PROFILE" == "groq" ]] && [[ -z "${QAGENT_OPENAI_APIKEY:-}" ]] && [[ ! -f "$QAGENT_ROOT/qagent-secrets.properties" ]]; then
    error "Groq credentials are missing; refusing to start the API."
    return 1
  fi

  (cd "$QAGENT_ROOT"; nohup java -jar "$jar" --spring.profiles.active="$QAGENT_PROFILE" >> "$QAGENT_LOG_FILE" 2>&1 </dev/null & echo $! > "$QAGENT_PID_FILE")

  printf '  Waiting for API'
  local attempt
  for attempt in $(seq 1 90); do
    if api_ready; then
      printf '\n'
      success "QAgent API is ready"
      return 0
    fi
    printf '.'
    sleep 2
  done
  printf '\n'
  error "QAgent did not become ready. Inspect: $QAGENT_LOG_FILE"
  return 1
}

stop_engine() {
  if [[ -f "$QAGENT_PID_FILE" ]]; then
    local pid
    pid=$(cat "$QAGENT_PID_FILE")
    if [[ "$pid" =~ ^[0-9]+$ ]] && kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
      success "QAgent process stop requested (PID $pid)"
    fi
    rm -f "$QAGENT_PID_FILE"
  else
    info "No QAgent process started by this CLI was recorded."
  fi
}
