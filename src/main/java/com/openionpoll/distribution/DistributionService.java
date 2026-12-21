package com.openionpoll.distribution;

import com.openionpoll.audience.Contact;
import com.openionpoll.audience.ContactRepository;
import com.openionpoll.common.ApiException;
import com.openionpoll.poll.Poll;
import com.openionpoll.poll.PollRepository;
import com.openionpoll.poll.PollStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class DistributionService {

    private final PollRepository pollRepository;
    private final ContactRepository contactRepository;
    private final PollDistributionRepository distributionRepository;

    public DistributionService(
            PollRepository pollRepository,
            ContactRepository contactRepository,
            PollDistributionRepository distributionRepository) {
        this.pollRepository = pollRepository;
        this.contactRepository = contactRepository;
        this.distributionRepository = distributionRepository;
    }

    @Transactional
    public int queueDistribution(Long pollId, List<String> targetGroupCodes, boolean sendToAll) {
        Poll poll = pollRepository.findById(pollId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Poll not found: " + pollId));

        if (poll.getStatus() == PollStatus.CLOSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot distribute a CLOSED poll");
        }
        if (poll.getStatus() == PollStatus.DRAFT) {
            poll.setStatus(PollStatus.ACTIVE);
            pollRepository.save(poll);
        }

        List<Contact> recipients;
        if (sendToAll || targetGroupCodes == null || targetGroupCodes.isEmpty()) {
            recipients = contactRepository.findByActiveTrue();
        } else {
            List<String> upperCodes = targetGroupCodes.stream().map(c -> c.trim().toUpperCase()).toList();
            recipients = contactRepository.findActiveByGroupCodes(upperCodes);
        }

        int queued = 0;
        for (Contact contact : recipients) {
            if (distributionRepository.existsByPollIdAndContactId(pollId, contact.getId())) {
                continue;
            }
            PollDistribution dist = new PollDistribution();
            dist.setPoll(poll);
            dist.setContact(contact);
            dist.setToken(UUID.randomUUID().toString().replace("-", ""));
            dist.setDeliveryStatus(DeliveryStatus.PENDING);
            distributionRepository.save(dist);
            queued++;
        }
        return queued;
    }

    public List<PollDistribution> getDistributions(Long pollId) {
        return distributionRepository.findByPollIdOrderByCreatedAtDesc(pollId);
    }
}
