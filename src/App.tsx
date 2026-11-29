/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

export default function App() {
  return (
    <main className="min-h-screen bg-[#121417] text-[#ECEFF4] flex items-center justify-center p-6">
      <div className="max-w-xl w-full rounded-lg border border-[#2E3540] bg-[#1B1F24] p-6 space-y-4">
        <div className="flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <img
              src="/assets/aistudio/Gemini_Generated_Image_xwzz9hxwzz9hxwzz_4a304a74.jpg"
              alt="Seamless Texture Studio logo"
              className="w-10 h-10 rounded-lg object-cover border border-[#2E3540]"
            />
            <h1 className="text-lg font-semibold tracking-tight text-[#38BDF8]">
              Seamless Texture Studio (Native Android Project)
            </h1>
          </div>
          <span className="text-xs font-mono text-[#9AA4B2] shrink-0">API 24 – 36</span>
        </div>
        <p className="text-sm text-[#9AA4B2] leading-relaxed">
          This repository contains the native Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0
          Android Studio project alongside automated JVM unit tests and the GitHub Actions CI
          workflow for building Debug/Release APKs and Release AABs.
        </p>
        <div className="rounded border border-[#2E3540] bg-[#121417] p-3 text-xs font-mono text-[#ECEFF4] space-y-1">
          <div>./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease</div>
        </div>
      </div>
    </main>
  );
}
