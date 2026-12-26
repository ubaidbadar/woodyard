#!/usr/bin/env python3
"""Shares the phone tests out over several emulators: `pick_tests.py 2 5` prints the tests of the 2nd of 5.

The tests are read from the source, so a new one is never forgotten. Each goes to the emulator with the least to do,
the longest first; SECONDS holds only the ones that take clearly longer than the rest.
"""
import pathlib
import re
import sys

SECONDS = {
    "newOwnerFullDay": 36, "cashPurchasePaidNowAndLater": 23, "screensStayLight": 22, "typingRedrawsOnlyWhatShowsIt": 18,
    "sentOnOnePageThenChanged": 17, "googleSetupWaitsForSummaryAndWorkshopAdvanceIsSaved": 16, "onlyWeightsAreTyped": 16,
    "optionalBusinessLogoCanBeReplacedRemovedAndSaved": 12, "warehousePhotoIsSharedByCreateListDetailAndEdit": 10,
    "advanceWagesAndStockIn": 10,
}
OTHERS = 4


def tests():
    for file in sorted(pathlib.Path("app/src/androidTest").rglob("*.kt")):
        # These need the test database beside them (qa/real_books.sh).
        if file.parent.name == "real":
            continue
        text = file.read_text()
        package = re.search(r"^package (\S+)", text, re.M)
        # The class a test stands in is the last one that starts before it.
        classes = [(m.start(), m[1]) for m in re.finditer(r"^(?:internal )?class (\w+)", text, re.M)]
        for m in re.finditer(r"@Test\b[^{=]*?\bfun (\w+)\(", text):
            name = [c for at, c in classes if at < m.start()][-1]
            yield f"{package[1]}.{name}#{m[1]}"


def shares(count):
    result = [[0, []] for _ in range(count)]
    for test in sorted(tests(), key=lambda t: (-SECONDS.get(t.split("#")[1], OTHERS), t)):
        least = min(result, key=lambda share: share[0])
        least[0] += SECONDS.get(test.split("#")[1], OTHERS)
        least[1].append(test)
    return [chosen for _, chosen in result]


if __name__ == "__main__":
    number, count = int(sys.argv[1]), int(sys.argv[2])
    print(",".join(shares(count)[number - 1]))
