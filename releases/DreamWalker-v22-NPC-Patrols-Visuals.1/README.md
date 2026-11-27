# DreamWalker v22 NPC Patrols · Visuals 1

Minecraft 1.20.1, Fabric, Java 17.

- `DreamWalker-v22-NPC-Patrols-Visuals.1.jar` заменяет основной JAR NPC Patrols в `mods` клиента и сервера.
- `excalibur-dreamwalker.zip` кладётся в `resourcepacks` клиента. Автор оригинального Excalibur — Maffhew. Публикация этой версии согласована с автором. [Excalibur на CurseForge](https://www.curseforge.com/minecraft/texture-packs/excalibur)
- Команды `/dwvisual original` и `/dwvisual alt` переключают вид города. При активном ресурспаке эти команды также выбирают его палитру.

Сборка основана на опубликованном NPC Patrols с версией, заканчивающейся на `.forms.6`. Скрипт `Bloodborne-Startup/bush-restoration/package_npc_patrols_update.py` принимает этот JAR, пути к именованным зависимостям Minecraft/Fabric/Yarn для 1.20.1 и TinyRemapper. Скрипт компилирует изменённые классы, ремапит их и добавляет регистрации mixin. Для списка входов запустите его с `--help`.
