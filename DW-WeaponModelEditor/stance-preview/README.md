# dreamwalker-weapon 1.1.0

Мод для Minecraft Forge 1.7.10. Один собранный JAR для клиента и сервера.
В нём три группы предметов — «Дикий Запад», HandmadeGuns и TechGuns.
Регистрационные ID оставленных предметов совпадают с 1.0.0. Предметы с
удалёнными ID исчезнут из старых сохранений при подтверждении пропущенных объектов Forge.

| Действие | Управление |
| --- | --- |
| Поднять или опустить предмет | ПКМ |
| Выстрел, бросок или удар | ЛКМ с поднятым предметом |
| Анимация перезарядки стрелкового оружия | R, переназначается в настройках |
| Поставить Гатлинг или газету | Присесть и нажать ПКМ по верхней стороне блока |

Установленный Гатлинг использует полную модель, газета лежит плашмя.
Разрушение возвращает исходный предмет. Гранаты, динамит и коктейль
летят как предметы без взрыва. Лук выпускает стрелу после натяжения,
арбалеты выпускают её сразу и затем взводятся. Лопата M1943 в поднятом
положении использует скорость и правила добычи каменной лопаты.

## Сборка в рабочем пространстве DreamWalker

Нужны JDK 17 для компиляции под Java 8, Python 3, Forge 1.7.10 с SRG
именами, HandmadeGuns Overdrive 3.2.8, оригинальный TechGuns beta
1.2 alphatest4.1 и установленные ресурсы HandmadeGuns.
Скрипт сборки находит эти входы в локальном рабочем пространстве DreamWalker.

    & 'C:\Users\vakir\.codex\dreamwalker\Assert-Workspace.ps1'
    . 'C:\Users\vakir\.codex\dreamwalker\Initialize-Environment.ps1'
    Set-Location E:\DreamWalker
    & '.\DW-WeaponModelEditor\stance-preview\build.ps1'
    python DW-WeaponModelEditor/stance-preview/bundle/build.py --hmg .local/weaponeditor/grip-live/mods/HandmadeGunsOverdrive-3.2.8.jar --addon .local/weaponeditor/catalog-all/DW-Weapon-Poses-preview.jar --output .local/weaponeditor/dreamwalker-weapon.jar --techguns .local/weaponeditor/techguns-review/Techguns.beta.1.2_alphatest4.1.jar --techguns-manifest DW-WeaponModelEditor/stance-preview/build-data/native-techguns.json

Готовые таблицы поз и отбор предметов находятся в resources/stance и
build-data. Скрипт bundle/prepare_revision.py применяет совместимый экспорт
редактора к прежнему пакету. Скрипт bundle/prepare_western_models.py
преобразует исходный архив Blockbench в ресурсы для кадров арбалетов и луков.
Сгенерированные ресурсы включены в исходники.
