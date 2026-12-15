package vn.anlogistics.tms.notification.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;
import vn.anlogistics.tms.notification.application.OutboundMessageSender;
import vn.anlogistics.tms.notification.domain.EmailMask;

/**
 * Gửi email bằng Amazon SES v2 (ADR-28). Thông tin xác thực lấy từ vai trò của máy chủ EC2, không có khoá trong cấu
 * hình. Không log địa chỉ nhận ở dạng đầy đủ.
 */
@Component
@ConditionalOnProperty(name = "tms.mail.sender", havingValue = "ses")
class SesEmailSender implements OutboundMessageSender {

    private static final Logger LOG = LoggerFactory.getLogger(SesEmailSender.class);

    private final SesV2Client client;
    private final String from;

    SesEmailSender(@Value("${tms.mail.from}") String from, @Value("${tms.mail.ses.region}") String region) {
        this.from = from;
        this.client = SesV2Client.builder().region(Region.of(region)).build();
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public Result send(Message message) {
        try {
            client.sendEmail(SendEmailRequest.builder()
                    .fromEmailAddress(from)
                    .destination(Destination.builder()
                            .toAddresses(message.recipient())
                            .build())
                    .content(EmailContent.builder()
                            .simple(software.amazon.awssdk.services.sesv2.model.Message.builder()
                                    .subject(utf8(message.subject()))
                                    .body(Body.builder()
                                            .html(utf8(message.htmlBody()))
                                            .text(utf8(message.textBody()))
                                            .build())
                                    .build())
                            .build())
                    .build());
            return new Result.Sent();
        } catch (SesV2Exception e) {
            String code = e.awsErrorDetails() == null
                    ? "SES_ERROR"
                    : e.awsErrorDetails().errorCode();
            LOG.warn("SES từ chối thư tới {}: {}", EmailMask.mask(message.recipient()), code);
            return new Result.Failed(code);
        } catch (RuntimeException e) {
            LOG.warn(
                    "Gửi thư tới {} lỗi: {}",
                    EmailMask.mask(message.recipient()),
                    e.getClass().getSimpleName());
            return new Result.Failed("SEND_ERROR");
        }
    }

    private static Content utf8(String text) {
        return Content.builder().charset("UTF-8").data(text).build();
    }
}
