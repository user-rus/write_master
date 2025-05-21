package bondarenko.write_master.service;

import bondarenko.write_master.config.BotConfig;
import bondarenko.write_master.model.Appointment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.*;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
@Slf4j
@RequiredArgsConstructor
public class MasterBot extends TelegramLongPollingBot {

    private static final String MASTER_PASSWORD = "1234";

    private final AppointmentService appointmentService;
    private final BotConfig botConfig;

    private final Map<Long, String> userStates = new HashMap<>();
    private final Map<Long, String> userNames = new HashMap<>();
    private final Map<Long, String> userPhones = new HashMap<>();
    private final Map<Long, LocalDate> selectedDates = new HashMap<>();

    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private final DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm");

    @Override
    public String getBotUsername() {
        return botConfig.getName();
    }

    @Override
    public String getBotToken() {
        return botConfig.getKey();
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasMessage()) {
            Message message = update.getMessage();
            Long chatId = message.getChatId();
            String text = message.hasText() ? message.getText() : "";

            // Обработка команд мастера
            if (text.equals("/view")) {
                askForMasterPassword(chatId);
                return;
            } else if (isWaitingForMasterPassword(chatId)) {
                handleMasterPassword(chatId, text);
                return;
            } else if (isMasterAuthenticated(chatId)) {
                if (text.equals("Сегодня")) {
                    showTodaysAppointments(chatId);
                    return;
                } else if (text.equals("Завтра")) {
                    handlePeriodCommand(chatId, text);
                    return;
                } else if (text.equals("Неделя")) {
                    handlePeriodCommand(chatId, text);
                    return;
                } else if (text.equals("Месяц")) {
                    handlePeriodCommand(chatId, text);
                    return;
                } else if (text.equals("Все записи")) {
                    handlePeriodCommand(chatId, text);
                    return;
                } else if (text.equals("Выход")) {
                    userStates.remove(chatId);
                    sendMessage(chatId, "Сеанс мастера завершен");
                    return;
                }
            }

            // Основная обработка сообщений
            handleMessage(message);
        } else if (update.hasCallbackQuery()) {
            handleCallbackQuery(update.getCallbackQuery());
        }
    }


    private void askForMasterPassword(Long chatId) {
        sendMessage(chatId, "🔐 Введите пароль мастера:");
        userStates.put(chatId, "WAITING_FOR_MASTER_PASSWORD");
    }

    private void handleMasterPassword(Long chatId, String password) {
        if (password.equals(MASTER_PASSWORD)) {
            userStates.put(chatId, "MASTER_AUTHENTICATED");
            showMasterMenu(chatId);
        } else {
            sendMessage(chatId, "❌ Неверный пароль");
            userStates.remove(chatId);
        }
    }

    private void showMasterMenu(Long chatId) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText("Выберите действие:");

        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        List<KeyboardRow> rows = new ArrayList<>();

        KeyboardRow row1 = new KeyboardRow();
        row1.add("Сегодня");
        row1.add("Завтра");

        KeyboardRow row2 = new KeyboardRow();
        row2.add("Неделя");
        row2.add("Месяц");

        KeyboardRow row3 = new KeyboardRow();
        row3.add("Все записи");

        rows.add(row1);
        rows.add(row2);
        rows.add(row3);

        keyboard.setKeyboard(rows);
        keyboard.setResizeKeyboard(true);
        message.setReplyMarkup(keyboard);


        KeyboardRow exitRow = new KeyboardRow();
        exitRow.add("Выход");
        rows.add(exitRow);

        keyboard.setKeyboard(rows);
        keyboard.setResizeKeyboard(true);
        message.setReplyMarkup(keyboard);



        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void showTodaysAppointments(Long chatId) {
        LocalDate today = LocalDate.now();
        List<Appointment> appointments = appointmentService.getAppointmentsForPeriod(today, today);
        String message = appointmentService.formatAppointments(appointments);
        sendMessage(chatId, message);
    }

    private void handlePeriodCommand(Long chatId, String text) {
        try {
            LocalDate startDate = LocalDate.now();
            LocalDate endDate = startDate;

            switch (text) {
                case "Завтра":
                    startDate = LocalDate.now().plusDays(1);
                    break;
                case "Неделя":
                    endDate = startDate.plusDays(7);
                    break;
                case "Месяц":
                    endDate = startDate.plusMonths(1);
                    break;
                case "Все записи":
                    List<Appointment> allAppointments = appointmentService.getAllAppointments();
                    String message = appointmentService.formatAppointments(allAppointments);
                    sendMessage(chatId, message);
                    return;
            }

            List<Appointment> appointments = appointmentService.getAppointmentsForPeriod(startDate, endDate);
            String message = appointmentService.formatAppointments(appointments);
            sendMessage(chatId, message);
        } catch (Exception e) {
            sendMessage(chatId, "❌ Ошибка при получении записей");
            log.error("Ошибка при обработке команды периода", e);
        }
    }

    private boolean isWaitingForMasterPassword(Long chatId) {
        return "WAITING_FOR_MASTER_PASSWORD".equals(userStates.get(chatId));
    }

    private boolean isMasterAuthenticated(Long chatId) {
        return "MASTER_AUTHENTICATED".equals(userStates.get(chatId));
    }

    ///////////////////////////////////////
    private void handleMessage(Message message) {
        Long chatId = message.getChatId();

        if (message.hasText()) {
            String text = message.getText();

            if (text.equals("/start")) {
                startConversation(chatId);
            } else if (isWaitingForName(chatId)) {
                saveClientName(chatId, text);
                askForPhone(chatId);
            } else if (isWaitingForPhone(chatId)) {
                if (text.equals("⌨ Ввести вручную")) {
                    sendMessage(chatId, "Пожалуйста, введите номер телефона в формате +79991234567:");
                } else {
                    saveClientPhone(chatId, text);
                    showDateSelection(chatId);
                }
            }
        } else if (message.hasContact() && isWaitingForPhone(chatId)) {
            String phoneNumber = message.getContact().getPhoneNumber();
            saveClientPhone(chatId, phoneNumber);
            showDateSelection(chatId);
        }
    }

    private void handleCallbackQuery(CallbackQuery callbackQuery) {
        Long chatId = callbackQuery.getMessage().getChatId();
        String data = callbackQuery.getData();

        try {
            if (data.startsWith("DATE_")) {
                LocalDate date = LocalDate.parse(data.substring(5));
                showTimeSelection(chatId, date);
            } else if (data.startsWith("TIME_")) {
                LocalTime time = LocalTime.parse(data.substring(5));
                confirmAppointment(chatId, time);
            } else if (data.equals("BACK_TO_DATES")) {
                showDateSelection(chatId);
            }

            execute(new AnswerCallbackQuery(callbackQuery.getId()));
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void startConversation(Long chatId) {
        sendPhoto(chatId);
        sendMessage(chatId, "Здравствуйте! Я мастер маникюра Наталья с 10-летним опытом. Давайте запишем вас на прием!");
        askForName(chatId);
    }

    private void askForName(Long chatId) {
        sendMessage(chatId, "Пожалуйста, напишите ваше имя:");
        userStates.put(chatId, "WAITING_FOR_NAME");
    }

    private void askForPhone(Long chatId) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText("Пожалуйста, поделитесь номером телефона:");

        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        List<KeyboardRow> keyboard = new ArrayList<>();

        // Кнопка "Поделиться номером"
        KeyboardRow contactRow = new KeyboardRow();
        KeyboardButton contactButton = new KeyboardButton();
        contactButton.setText("📱 Поделиться номером");
        contactButton.setRequestContact(true);
        contactRow.add(contactButton);

        // Кнопка "Ввести вручную"
        KeyboardRow manualRow = new KeyboardRow();
        KeyboardButton manualButton = new KeyboardButton();
        manualButton.setText("⌨ Ввести вручную");
        manualRow.add(manualButton);

        keyboard.add(contactRow);
        keyboard.add(manualRow);

        keyboardMarkup.setKeyboard(keyboard);
        keyboardMarkup.setOneTimeKeyboard(true);
        keyboardMarkup.setResizeKeyboard(true);

        message.setReplyMarkup(keyboardMarkup);
        userStates.put(chatId, "WAITING_FOR_PHONE");

        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void showDateSelection(Long chatId) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText("Выберите удобную дату:");
        log.info("выбирает дату");
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        LocalDate today = LocalDate.now();
        int columns = 3; // Количество колонок в таблице
        List<InlineKeyboardButton> currentRow = new ArrayList<>();

        // Добавляем кнопки на 14 дней вперед
        for (int i = 0; i < 14; i++) {
            LocalDate date = today.plusDays(i);

            InlineKeyboardButton button = new InlineKeyboardButton();
            button.setText(date.format(dateFormatter));
            button.setCallbackData("DATE_" + date.toString());

            currentRow.add(button);

            // Если набрали 3 кнопки в строке или это последняя дата
            if (currentRow.size() >= columns || i == 13) {
                rows.add(currentRow);
                currentRow = new ArrayList<>();
            }
        }

        markup.setKeyboard(rows);
        message.setReplyMarkup(markup);
        userStates.put(chatId, "WAITING_FOR_DATE");

        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void showTimeSelection(Long chatId, LocalDate date) {
        List<LocalTime> bookedTimes = appointmentService.getBookedTimesForDate(date);

        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText("Выберите время для " + date.format(dateFormatter) + ":");
        log.info("выбирает время");
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> currentRow = new ArrayList<>();

        LocalTime startTime = LocalTime.of(10, 0);
        LocalTime endTime = LocalTime.of(20, 0);
        int intervalMinutes = 30;

        LocalTime time = startTime;
        while (time.isBefore(endTime)) {
            if (!bookedTimes.contains(time)) {
                InlineKeyboardButton button = new InlineKeyboardButton();
                button.setText(time.format(timeFormatter));
                button.setCallbackData("TIME_" + time.toString());
                currentRow.add(button);

                if (currentRow.size() >= 4) {
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                }
            }
            time = time.plusMinutes(intervalMinutes);
        }

        if (!currentRow.isEmpty()) {
            rows.add(currentRow);
        }

        // Кнопка "Назад"
        List<InlineKeyboardButton> backRow = new ArrayList<>();
        InlineKeyboardButton backButton = new InlineKeyboardButton();
        backButton.setText("← Назад к выбору даты");
        backButton.setCallbackData("BACK_TO_DATES");
        backRow.add(backButton);
        rows.add(backRow);

        markup.setKeyboard(rows);
        message.setReplyMarkup(markup);
        selectedDates.put(chatId, date);
        userStates.put(chatId, "WAITING_FOR_TIME");

        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void confirmAppointment(Long chatId, LocalTime time) {
        LocalDate date = selectedDates.get(chatId);
        String name = userNames.get(chatId);
        String phone = userPhones.get(chatId);

        // Добавим проверку
        if (name == null || phone == null) {
            sendMessage(chatId, "❌ Ошибка: Не найдены ваши данные. Пожалуйста, начните запись заново (/start)");
            userStates.remove(chatId);
            return;
        }

        try {
            appointmentService.createAppointment(name, phone, date.atTime(time).toString());

            sendMessage(chatId, "✅ Запись успешно создана!\n\n" +
                    "📅 Дата: " + date.format(dateFormatter) + "\n" +
                    "⏰ Время: " + time.format(timeFormatter) + "\n" +
                    "👩‍💼 Мастер: Наталья\n\n" +
                    "Если вам нужно отменить запись, пожалуйста, сообщите заранее.");
        } catch (Exception e) {
            sendMessage(chatId, "❌ Ошибка при создании записи: " + e.getMessage());
            log.error("Ошибка при создании записи", e);
        } finally {
            // Очищаем состояние в любом случае
            userStates.remove(chatId);
            userNames.remove(chatId);
            userPhones.remove(chatId);
            selectedDates.remove(chatId);
        }
    }

    private void sendMessage(Long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText(text);
        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void sendPhoto(Long chatId) {
        try (InputStream inputStream = getClass().getResourceAsStream("/image/price2.jpg")) {
            if (inputStream == null) {
                throw new RuntimeException("Файл не найден: /image/price2.jpg");
            }

            InputFile inputFile = new InputFile(inputStream, "price2.jpg");
            SendPhoto sendPhoto = new SendPhoto();
            sendPhoto.setChatId(chatId.toString());
            sendPhoto.setPhoto(inputFile);

            execute(sendPhoto);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void saveClientName(Long chatId, String name) {
        userNames.put(chatId, name.trim());
    }

    private void saveClientPhone(Long chatId, String phone) {
        // Очистка номера от лишних символов
        String cleanedPhone = phone.replaceAll("[^0-9+]", "");

        // Добавляем +7 если номер начинается с 7 или 8
        if (cleanedPhone.startsWith("7") && !cleanedPhone.startsWith("+7")) {
            cleanedPhone = "+" + cleanedPhone;
        } else if (cleanedPhone.startsWith("8")) {
            cleanedPhone = "+7" + cleanedPhone.substring(1);
        }

        userPhones.put(chatId, cleanedPhone);
    }

    private boolean isWaitingForName(Long chatId) {
        return "WAITING_FOR_NAME".equals(userStates.get(chatId));
    }

    private boolean isWaitingForPhone(Long chatId) {
        return "WAITING_FOR_PHONE".equals(userStates.get(chatId));
    }
}
