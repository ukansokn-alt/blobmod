# Blob Body (Fabric 1.20, client-only)

Сборка:
1. Проще всего: https://fabricmc.net/develop/template/ -> Minecraft 1.20, Yarn, Fabric API, Java 17, без Kotlin/data-gen.
   Скачай шаблон, удали его `src/main`, положи сюда мою папку `src/main`, в `fabric.mod.json` проверь id/entrypoints.
   (Или используй мои build.gradle/gradle.properties + `gradle wrapper --gradle-version 8.5`.)
2. `./gradlew build` -> jar в `build/libs/` (без `-sources`), кидай в mods вместе с Fabric API.

Управление: H = вкл/выкл мод, G = рассыпаться на кубы.
Лазание: зажать ПРЫЖОК + ВПЕРЁД у стены (SHIFT = висеть на месте), хват ~7 сек, сбрасывается на земле.
Падение с ~3+ блоков = рассыпаешься; с ~1+ блока = сквош со звуком слайма.
Вода = лодка (плывёшь чуть быстрее, всплываешь; SHIFT = нырнуть).
