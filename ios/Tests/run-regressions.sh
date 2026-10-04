#!/bin/bash
set -eu
repo_root="$(cd "$(dirname "$0")/../.." && pwd)"
test_dir="$repo_root/ios/Tests"
source_dir="$repo_root/ios/Donggong"
check_dir="$(mktemp -d "${TMPDIR:-/tmp}/donggong-regressions.XXXXXX")"
trap 'rm -rf "$check_dir"' EXIT

compile_check() {
    local name="$1"
    shift
    xcrun swiftc -parse-as-library -swift-version 6 -module-cache-path "$check_dir/modules" \
        "$@" "$test_dir/$name.swift" -o "$check_dir/$name"
    "$check_dir/$name" "$check_dir/library.store"
}

compile_check PersistenceChecks "$source_dir/Model/Models.swift" "$source_dir/Model/Favorites.swift" "$source_dir/Data/LibraryStore.swift"
compile_check TagCompletionChecks "$source_dir/Model/Models.swift" "$source_dir/Model/TagCompletion.swift"
compile_check ReaderBackSwipeChecks "$source_dir/Model/ReaderBackSwipe.swift"
compile_check CancellationChecks "$source_dir/Core/BlockingWork.swift"
compile_check HomeModelChecks "$source_dir/UI/Home/HomeModel.swift"

# The UIKit image wrapper is replaced only for macOS; all cache logic is unchanged.
sed '/^import UIKit$/d' "$source_dir/Core/ImagePipeline.swift" > "$check_dir/ImagePipeline.swift"
compile_check ImageCacheChecks "$check_dir/ImagePipeline.swift" "$source_dir/Core/BlockingWork.swift" "$source_dir/Model/Models.swift" "$source_dir/Model/ImageCacheLimit.swift"
