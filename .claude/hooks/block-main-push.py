#!/usr/bin/env python3
"""Claude Code PreToolUse(Bash) 훅: main 브랜치로의 git push 를 차단한다."""
import json
import os
import re
import shlex
import subprocess
import sys

PROTECTED = "main"
SEPARATORS = set(";&|()\n`")
GIT_VALUE_OPTS = {"-C", "-c", "--git-dir", "--work-tree", "--namespace"}
PUSH_VALUE_OPTS = {"-o", "--push-option", "--receive-pack", "--exec", "--repo"}


def deny(detail):
    print(json.dumps({"hookSpecificOutput": {
        "hookEventName": "PreToolUse",
        "permissionDecision": "deny",
        "permissionDecisionReason":
            f"main 브랜치 푸시는 금지되어 있습니다 ({detail}). "
            "우회하지 말고 develop 등 다른 브랜치에 푸시한 뒤 PR 을 사용하세요.",
    }}))
    sys.exit(0)


def git(cwd, *args):
    result = subprocess.run(["git", "-C", cwd, *args], capture_output=True, text=True)
    return result.stdout.strip() if result.returncode == 0 else ""


def segments(command):
    lexer = shlex.shlex(command.replace("\\\n", " "), posix=True, punctuation_chars=";&|()\n`")
    lexer.whitespace = " \t\r"
    lexer.whitespace_split = True
    lexer.commenters = ""
    current = []
    for token in lexer:
        if token and set(token) <= SEPARATORS:
            yield current
            current = []
        else:
            current.append(token)
    yield current


def drop_redirects(tokens):
    kept, skip = [], False
    for token in tokens:
        if skip:
            skip = False
        elif re.match(r"^\d*[<>]", token):
            skip = re.fullmatch(r"\d*[<>]+", token) is not None
        else:
            kept.append(token)
    return kept


def check_push(args, cwd, branch):
    positional, skip = [], False
    for arg in args:
        if skip:
            skip = False
        elif arg in PUSH_VALUE_OPTS:
            skip = True
        elif arg in ("--all", "--branches", "--mirror"):
            deny(f"{arg} 는 main 을 포함합니다")
        elif not arg.startswith("-"):
            positional.append(arg)

    refspecs = positional[1:]
    if not refspecs:
        target = git(cwd, "rev-parse", "--abbrev-ref", f"{branch}@{{push}}")
        if branch == PROTECTED or target.endswith(f"/{PROTECTED}"):
            deny("현재 브랜치의 푸시 대상이 main 입니다")
    for spec in refspecs:
        dst = spec.lstrip("+").split(":")[-1]
        dst = re.sub(r"^(refs/)?heads/", "", dst)
        if dst in ("HEAD", "@"):
            dst = branch
        if dst == PROTECTED:
            deny(f"대상: {spec}")
        if not dst or any(c in dst for c in "$*"):
            deny(f"대상 브랜치를 확인할 수 없음: {spec} — 브랜치 이름을 직접 적으세요")


def check(command, cwd, branch=None, depth=0):
    if depth > 3:
        return
    for raw in segments(command):
        tokens = drop_redirects(raw)
        names = [os.path.basename(t) for t in tokens]
        if names[:1] == ["cd"] and len(tokens) > 1:
            cwd = os.path.join(cwd, os.path.expanduser(tokens[1]))
            branch = None
            continue
        # bash -c "...", eval "..." 안쪽도 검사
        if any(n in ("bash", "sh", "zsh", "eval") for n in names):
            for token in tokens:
                if "push" in token and " " in token:
                    check(token, cwd, branch, depth + 1)
        if "git" not in names:
            continue
        rest = tokens[names.index("git") + 1:]
        git_cwd = cwd
        while rest and rest[0].startswith("-"):
            opt = rest.pop(0)
            if opt in GIT_VALUE_OPTS and rest:
                value = rest.pop(0)
                if opt == "-C":
                    git_cwd = os.path.join(git_cwd, os.path.expanduser(value))
        if not rest:
            continue
        sub, args = rest[0], rest[1:]
        if sub in ("checkout", "switch"):
            # 같은 명령 안에서 브랜치를 바꾼 뒤 푸시하는 경우를 추적
            for i, arg in enumerate(args):
                if arg in ("-b", "-B", "-c", "-C") and i + 1 < len(args):
                    branch = args[i + 1]
                    break
                if arg == PROTECTED or (not arg.startswith("-") and
                                        git(git_cwd, "rev-parse", "--verify", f"refs/heads/{arg}")):
                    branch = arg
                    break
        elif sub == "push":
            here = branch if branch and git_cwd == cwd else git(git_cwd, "branch", "--show-current")
            check_push(args, git_cwd, here)


def main():
    payload = json.load(sys.stdin)
    command = payload.get("tool_input", {}).get("command", "")
    if "push" not in command:
        return
    try:
        check(command, payload.get("cwd") or os.getcwd())
    except ValueError:  # 따옴표가 맞지 않는 등 파싱 불가
        if re.search(r"\bgit\b[^\n;&|]*\bpush\b[^\n;&|]*\bmain\b", command):
            deny("명령을 해석할 수 없고 main 푸시로 보입니다")


main()
