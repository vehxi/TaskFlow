package ru.vehxi.taskflow.tasks.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import ru.vehxi.taskflow.common.web.MutationResponse;
import ru.vehxi.taskflow.tasks.web.TaskViews;

/** Delivers task notifications after the task transaction has committed. */
@Service
public class TaskMailService {
    private static final Logger LOG = LoggerFactory.getLogger(TaskMailService.class);
    private final JavaMailSender mailSender;
    private final String sender;
    private final String baseUrl;

    /** Configures mail delivery and the address used in task links.
     * @param mailSender Spring SMTP client
     * @param sender sender address
     * @param baseUrl public address of the TaskFlow interface */
    public TaskMailService(JavaMailSender mailSender, @Value("${app.mail.from}") String sender,
            @Value("${app.base-url}") String baseUrl) {
        this.mailSender = mailSender;
        this.sender = sender;
        this.baseUrl = baseUrl.strip().replaceAll("/+$", "");
    }

    /** Attempts delivery for a committed command and reports the outcome.
     * @param saved committed task and optional email data
     * @return saved card and notification status */
    public MutationResponse<TaskViews.Detail> complete(TaskService.CommandResult saved) {
        var task = saved.task();
        var email = saved.email();
        if (email == null) return MutationResponse.withoutNotification(task);

        var message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(email.recipientEmail());
        message.setSubject(email.subject());
        message.setText("""
                Задача: %s
                Проект: %s
                Срок: %s
                Открыть задачу: %s/tasks/%d
                """.formatted(task.title(), task.projectName(), task.dueDate(), baseUrl, task.id()));
        try {
            mailSender.send(message);
            return new MutationResponse<>(task, "SENT", null);
        } catch (MailException failure) {
            LOG.warn("Task notification failed for task {} ({})", task.id(), failure.getClass().getSimpleName());
            return new MutationResponse<>(task, "FAILED", "Данные сохранены. Уведомление не отправлено.");
        }
    }

    /** Address and subject selected while saving the task.
     * @param recipientEmail current assignee's address
     * @param subject subject describing the event */
    public record Email(String recipientEmail, String subject) { }
}
