check_dependencies() {

    echo ""
    step "Checking environment"

    if command -v java >/dev/null 2>&1; then
        success "Java detected"
    else
        error "Java 17+ is required"
        return 1
    fi

    if command -v mvn >/dev/null 2>&1; then
        success "Maven detected"
    else
        error "Maven is required"
        return 1
    fi

    if command -v curl >/dev/null 2>&1; then
        success "curl detected"
    else
        error "curl is required"
        return 1
    fi

    if command -v jq >/dev/null 2>&1; then
        success "jq detected"
    else
        warning "jq is missing: JSON formatting will be limited"
    fi
}