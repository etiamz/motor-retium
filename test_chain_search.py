#!/usr/bin/env python3

# $ black -l 80 test_chain_search.py

import sys

from drive_chain_search import render, run

# Each pair is `(target, level)`.
SUCCESSFUL_PAIRS = [(15, 5), (31, 7), (77, 8), (127, 10), (1000, 12)]
EXHAUSTED_PAIRS = [(15, 4), (31, 6), (77, 7), (127, 9), (1000, 11)]


def check_successful_pairs() -> None:
    for target, level in SUCCESSFUL_PAIRS:
        print(f"Testing {target} at level {level}...")
        chain = run(target, level)
        if chain is None:
            sys.exit(f"Unexpected exhaustion at level {level} for {target}")
        if len(chain) != level + 1:
            sys.exit(f"Expected {level + 1} chain elements, got {len(chain)}")
        if chain[0] != 1:
            sys.exit(f"Expected the start to be 1, got {chain[0]}")
        if chain[-1] != target:
            sys.exit(f"Expected the end to be {target}, got {chain[-1]}")
        # The driver checks each sum; any shortest chain is acceptable.
        render(chain)


def check_exhausted_pairs() -> None:
    for target, level in EXHAUSTED_PAIRS:
        print(f"Testing {target} at level {level}...")
        solution = run(target, level)
        if solution is not None:
            sys.exit(f"Expected level {level} to exhaust for {target}")


if __name__ == "__main__":
    check_successful_pairs()
    check_exhausted_pairs()
