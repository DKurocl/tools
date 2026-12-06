2026-12-06
Next: зібрати відновлені зміни, перевірити регресії та звірити галереї з результатом CI.

# Пілот Tools

| Пункт | Стан на початку продовження | Доказ |
| --- | --- | --- |
| Гілки та stash | Перевірено після fetch. Обидва stash порожні. | Tools на GitHub `918357a`, локальна синхронізація `0aca3c3`. Ядро локально і на GitHub `4e2f6de`. |
| Вихідна збірка | Перевірено. `verify` та `emulator` зелені. | [Tools 47650060431](https://github.com/DKurocl/tools/actions/runs/47650060431) |
| Ядро | Перевірено. | [Check skill 47650351641](https://github.com/DKurocl/pixel-apk/actions/runs/47650351641), [Scaffold gallery 47650351339](https://github.com/DKurocl/pixel-apk/actions/runs/47650351339) |
| Екрани, навігація, дозволи, приватний кадр | Відновлено локальні правки. Результат тестування ще відкритий. | `ToolsApp.kt`, `Permission.kt`, `MagnifierTool.kt`, `FrozenFrames.kt`, файли інструментів |
| Галерея до змін | Переглянуто 102 портретні та 8 горизонтальних PNG. | Артефакт `tools-checks` [базового запуску](https://github.com/DKurocl/tools/actions/runs/47650060431) |
| Перевірка маніфесту, підсумкова галерея та CI | Очікують перевірки. | Підсумкові посилання будуть додані після виконання. |

## Прогалини інструмента

- Базова галерея пропустила помилкову одиницю `NaN dB(A)` у стані очікування. Потрібна перевірка семантичного дерева.
- Перевірка імен та розміру кнопок не перевіряла роль перемикача і одиницю повзунка. Ці властивості мають входити до регресійного тесту.
- Передавання растрового зображення між процесами потребує явного рішення про приватність. Власник обрав приватний тимчасовий файл та окрему дію Save для галереї.

## Відновлені зміни

- `Common.kt`. Use shared actions and readings in the adaptive instrument layout.
- `Permission.kt`, `CompassTool.kt`. Recheck camera microphone and location grants on resume.
- `SensorFeed.kt`, `AngleTool.kt`. Restore the held angle and its reference.
- `LevelTool.kt`. Restore the held level and use shared controls.
- `LightTool.kt`. Present light statistics in the family grid.
- `MetalTool.kt`. Group metal detector feedback settings.
- `SoundTool.kt`. Present sound statistics without invalid readings.
- `TorchTool.kt`. Expose the torch switch and its brightness to accessibility.
- `Home.kt`. Build the home grid with shared destination tiles.
- `ToolsApp.kt`, `MainActivity.kt`, `MagnifierTool.kt`, `FrozenFrames.kt`, `ServicesTest.kt`. Restore the private magnifier frame and navigate with PageHost.
- `GalleryTest.kt`, `LandscapeGalleryTest.kt`, `Screens.kt`. Render permission errors and long sensor names in the galleries.
- Ядро a0c4f3a синхронізоване. check_family.py повернув Already up to date. У маніфестах APK v8 та CI 47650060431 різняться лише versionCode та versionName (8 і 9). VIBRATE був у v8. Мережевих дозволів немає.
- Home при 200% використовує широку плитку у вузькому вікні. HomeScaleTest звіряє координати двох перших плиток.
- Sound отримав шкалу 40, 60, 80, 100 dB(A) і підпис часового вікна. SoundScaleTest перевіряє шкалу та відсутність NaN.
- Level показує словесний стан у HeroCard, контрастну бульбашку та результат калібрування через MessageBar. Додано відтворення Activity з утриманим показом.
- Magnifier видає повторні повідомлення Save і помилки через MessageBar. FrameCacheTest перевіряє пікселі у новому екземплярі сховища та видалення копії.
- Після семи вимірювань запуску емулятор перевіряє Hold і Set zero після повороту та знищення процесу, системний Back і відкриття Torch дією плитки. Профілі окремо друкують кількість правил.
- AccessibilityTest тепер прокручує до кожного елемента і міряє реальну зону дотику. Для Torch окремо звіряє роль, стан і одиницю повзунка.
- ServicesTest відтворює видачу й відкликання дозволів після повернення з налаштувань та успішний повтор після недоступної камери.
- ToolHostTest перевіряє скасування жесту Back, збереження детальної сторінки і повернення до списку після підтвердженого Back.
- Емулятор 47653714676 повернувся до прокрученої сітки після Light. Профілювання шукало плитку Compass за межами екрана. Перевірка Home тепер використовує його нерухомий заголовок, пошук наступної плитки працює в обох напрямках.
- Збережено тест самого маршруту Magnifier: Freeze, відновлення saved instance state, повернення пікселів, Resume, видалення файлу. Запис у Pictures виконується поза UI-потоком.
- Тест скасування жесту знайшов дублювання saved-state key сторінки Sensors. У PageHost попередня сторінка з’являється для жесту лише після завершення переходу. Кнопка Back не запускає імітацію жесту.
- FrameCacheTest на Windows виявив відкритий файл після декодування. Явне закриття потоку дозволяє Resume видалити тимчасову копію.
- Після збільшення картки показів кнопка Add point перекривала Save також при звичайному шрифті. PageScaffold тепер резервує місце за реальною висотою FAB. Фільтри залишаються в компактному ряду, коли вміщуються, і переходять у радіогрупу за браком ширини.
- Галерея містить окремі кадри доступних після прокручування команд Freeze та Resume. Горизонтальний список із восьми екранів має три варіанти, як і портретні стани.
- Регресійні тести перевіряють контраст бульбашки за пікселями, взаємне положення Save і Add point та ширину радіорядків Magnifier при 200%.
- MotionPreferencesTest перевіряє Battery Saver та нульову шкалу анімації: під час жесту підкладка не з’являється, а підтверджений Back відкриває батьківську сторінку.
