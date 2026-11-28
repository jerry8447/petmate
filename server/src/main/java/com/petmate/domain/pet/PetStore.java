package com.petmate.domain.pet;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

/** 档案共享存储（MVP 内存实现；生产为 MySQL + 字段级 AES，4.1） */
@Service
public class PetStore {

    private final Map<String, PetRepo.Pet> pets = new ConcurrentHashMap<>();

    public PetStore() {
        for (PetRepo.Pet p : PetRepo.SEED) {
            pets.put(p.id(), p);
        }
    }

    public PetRepo.Pet save(PetRepo.Pet p) {
        pets.put(p.id(), p);
        return p;
    }

    public Optional<PetRepo.Pet> get(String id) {
        return Optional.ofNullable(pets.get(id));
    }

    public List<PetRepo.Pet> all() {
        return List.copyOf(pets.values());
    }
}
  
