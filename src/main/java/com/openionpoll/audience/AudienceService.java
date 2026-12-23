package com.openionpoll.audience;

import com.openionpoll.common.ApiException;
import org.apache.poi.ss.usermodel.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class AudienceService {

    private final AudienceGroupRepository groupRepository;
    private final ContactRepository contactRepository;

    public AudienceService(AudienceGroupRepository groupRepository, ContactRepository contactRepository) {
        this.groupRepository = groupRepository;
        this.contactRepository = contactRepository;
    }

    public List<AudienceGroup> listGroups() {
        return groupRepository.findAll();
    }

    @Transactional
    public AudienceGroup createGroup(String code, String name) {
        String normalized = code.trim().toUpperCase();
        if (groupRepository.findByCodeIgnoreCase(normalized).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Group code already exists: " + normalized);
        }
        AudienceGroup group = new AudienceGroup();
        group.setCode(normalized);
        group.setName(name.trim());
        return groupRepository.save(group);
    }

    public List<Contact> listContacts() {
        return contactRepository.findAll();
    }

    @Transactional
    public Contact createOrUpdateContact(String fullName, String phoneE164, String rollNumber, List<String> groupCodes) {
        String normalizedPhone = normalizePhone(phoneE164);
        Contact contact = contactRepository.findByPhoneE164(normalizedPhone).orElseGet(Contact::new);
        contact.setFullName(fullName.trim());
        contact.setPhoneE164(normalizedPhone);
        contact.setRollNumber(rollNumber != null ? rollNumber.trim() : null);
        contact.setActive(true);

        Set<AudienceGroup> groups = new HashSet<>();
        if (groupCodes != null) {
            for (String code : groupCodes) {
                AudienceGroup group = groupRepository.findByCodeIgnoreCase(code.trim())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Unknown group: " + code));
                groups.add(group);
            }
        }
        contact.setGroups(groups);
        return contactRepository.save(contact);
    }

    @Transactional
    public int importContactsFile(MultipartFile file) {
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        if (filename.endsWith(".xlsx") || filename.endsWith(".xls")) {
            return importExcel(file);
        }
        return importCsv(file);
    }

    @Transactional
    public int importExcel(MultipartFile file) {
        int count = 0;
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            boolean first = true;
            for (Row row : sheet) {
                String name = getCell(formatter, row.getCell(0));
                String phone = getCell(formatter, row.getCell(1));
                if (name.isBlank() && phone.isBlank()) continue;
                if (first && (phone.toLowerCase().contains("phone") || name.toLowerCase().contains("name"))) {
                    first = false;
                    continue;
                }
                first = false;
                if (name.isBlank() || phone.isBlank()) continue;
                String roll = getCell(formatter, row.getCell(2));
                String groupCell = getCell(formatter, row.getCell(3));
                List<String> groups = groupCell.isBlank() ? List.of()
                        : Arrays.stream(groupCell.split("[|,]")).map(String::trim).filter(s -> !s.isEmpty()).toList();
                createOrUpdateContact(name, phone, roll, groups);
                count++;
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to parse Excel file: " + e.getMessage());
        }
        return count;
    }

    private String getCell(DataFormatter formatter, Cell cell) {
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    @Transactional
    public int importCsv(MultipartFile file) {
        int count = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                if (first && line.toLowerCase().contains("phone")) {
                    first = false;
                    continue;
                }
                first = false;
                String[] parts = line.split(",");
                if (parts.length < 2) continue;
                String name = parts[0].trim();
                String phone = parts[1].trim();
                String roll = parts.length > 2 ? parts[2].trim() : "";
                List<String> groups = parts.length > 3
                        ? Arrays.stream(parts[3].split("\\|")).map(String::trim).filter(s -> !s.isEmpty()).toList()
                        : List.of();
                createOrUpdateContact(name, phone, roll, groups);
                count++;
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to parse CSV: " + e.getMessage());
        }
        return count;
    }

    private String normalizePhone(String raw) {
        String cleaned = raw.replaceAll("[^0-9+]", "");
        if (!cleaned.startsWith("+")) {
            cleaned = "+91" + cleaned;
        }
        return cleaned;
    }
}
