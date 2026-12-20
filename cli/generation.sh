#!/usr/bin/env bash

run_generation() {
  local repository="$1" mode="$2" integration="${3:-false}" execute="${4:-true}"
  require_command jq "jq" || return 1
  require_command curl "curl" || return 1
  repository=$(realpath "$repository" 2>/dev/null) || { error "Cannot resolve project path"; return 1; }
  [[ -d "$repository/.git" || -f "$repository/.git" ]] || { error "Target must be a Git repository: $repository"; return 1; }
  [[ -f "$repository/pom.xml" ]] || { error "Target must contain pom.xml (Maven project)"; return 1; }
  [[ "$mode" == "SINGLE" || "$mode" == "MULTI" ]] || { error "Mode must be SINGLE or MULTI"; return 1; }

  ensure_engine || return 1
  local payload result start end elapsed output
  payload=$(jq -n --arg path "$repository" --arg mode "$mode" --argjson integration "$integration" --argjson execute "$execute" \
    '{repositoryPath:$path, mode:$mode, generateUnit:true, generateIntegration:$integration, execute:$execute}') || return 1
  result=$(mktemp "${TMPDIR:-/tmp}/qagent-result.XXXXXX.json")

  step "Generating tests · $mode"
  info "Repository: $repository"
  info "Unit tests: enabled · Integration tests: $integration · Execute: $execute"
  info "The API request may take several minutes; do not close this terminal."
  start=$(date +%s)
  if ! curl --fail-with-body --silent --show-error --max-time 3600 \
      -X POST "$QAGENT_API_URL/api/v1/qagent/generate" \
      -H 'Content-Type: application/json' -d "$payload" -o "$result"; then
    error "Generation request failed. Check API logs: $QAGENT_LOG_FILE"
    [[ -s "$result" ]] && { printf '\n'; cat "$result"; printf '\n'; }
    rm -f "$result"
    return 1
  fi
  end=$(date +%s); elapsed=$((end-start))

  if ! jq -e '.project and .tests != null' "$result" >/dev/null 2>&1; then
    error "API returned an unexpected response. Raw response: $result"
    cat "$result"; return 1
  fi

  printf '\n%bGENERATION SUMMARY%b\n' "$BOLD$WHITE" "$RESET"
  printf '  Project             %s\n' "$(jq -r '.project' "$result")"
  printf '  Mode                %s\n' "$(jq -r '.mode' "$result")"
  printf '  Commits analyzed    %s\n' "$(jq -r '.commitsAnalyzed' "$result")"
  printf '  Source files        %s\n' "$(jq -r '.sourcesAnalyzed' "$result")"
  printf '  Tests generated     %s\n' "$(jq -r '.testsGenerated' "$result")"
  printf '  Duration            %ss\n' "$elapsed"
  printf '\n%bTEST RESULTS%b\n' "$BOLD$WHITE" "$RESET"
  jq -r '.tests[] | [.testClass, .status, (.suspectedBugs|length|tostring)] | @tsv' "$result" | \
    while IFS=$'\t' read -r test status bugs; do
      case "$status" in
        PASSED) color="$GREEN";;
        SUSPECTED_BUG) color="$RED";;
        *) color="$YELLOW";;
      esac
      printf '  %b%-34s %-18s suspected bugs: %s%b\n' "$color" "$test" "$status" "$bugs" "$RESET"
    done

  output=$(jq -r '.outputDirectory // empty' "$result")
  if [[ -n "$output" ]]; then
    printf '\n  %bOutput%b  %s\n' "$CYAN" "$RESET" "$output"
    if [[ -f "$output/report/qagent-report.md" ]]; then
      printf '  %bReport%b  %s\n' "$CYAN" "$RESET" "$output/report/qagent-report.md"
    fi
  fi
  local failures
  failures=$(jq -r '.failures[]? ' "$result")
  if [[ -n "$failures" ]]; then
    printf '\n%bWarnings / failures:%b\n%s\n' "$YELLOW" "$RESET" "$failures"
  fi
  rm -f "$result"
}

run_demo() {
  check_environment || return 1
  local kind="$1" mode destination
  printf '\n%bChoose generation mode%b\n' "$BOLD$WHITE" "$RESET"
  printf '  %b[1]%b SINGLE · one generalist agent\n' "$CYAN" "$RESET"
  printf '  %b[2]%b MULTI  · analyzer, writers and reviewer\n' "$CYAN" "$RESET"
  read -rp "  Mode > " pick
  case "$pick" in 1) mode=SINGLE;; 2) mode=MULTI;; *) error "Invalid mode"; return 2;; esac

  mkdir -p "$QAGENT_DEMO_HOME"
  destination="$QAGENT_DEMO_HOME/${kind}-$(date +%Y%m%d-%H%M%S)"
  step "Preparing $kind demo"
  create_demo_repo "$kind" "$destination" || return 1
  run_generation "$destination" "$mode" false true
}
