package main

import (
	"crypto/ed25519"
	"encoding/json"
	"net/url"
	"strings"
	"testing"
)

func TestValidateRelease(t *testing.T) {
	pub, private, err := ed25519.GenerateKey(nil)
	if err != nil {
		t.Fatal(err)
	}
	data, err := json.Marshal(release{Code: 67, Version: "2.4.43", Size: 20, Hash: strings.Repeat("a", 64)})
	if err != nil {
		t.Fatal(err)
	}
	signed := signedRelease{Data: data, Signature: ed25519.Sign(private, data)}
	body, _ := json.Marshal(signed)
	if info, err := validateRelease(body, pub, 66); err != nil || info == nil || info.Version != "2.4.43" {
		t.Fatalf("expected update, got %v %v", info, err)
	}
	if info, err := validateRelease(body, pub, 67); err != nil || info != nil {
		t.Fatalf("installed version must be ignored, got %v %v", info, err)
	}
	signed.Data = append(signed.Data, ' ')
	altered, _ := json.Marshal(signed)
	if _, err := validateRelease(altered, pub, 66); err == nil {
		t.Fatal("altered manifest should be rejected")
	}
}

func TestRedirectPolicy(t *testing.T) {
	for _, address := range []string{"http://github.com/foo", "https://github.com.example.com/foo", "https://github.com:82/foo"} {
		target, err := url.Parse(address)
		if err != nil || checkDownloadURL(target) == nil {
			t.Fatalf("unexpected redirect accepted: %s", address)
		}
	}
	target, _ := url.Parse("https://release-assets.githubusercontent.com/foo")
	if err := checkDownloadURL(target); err != nil {
		t.Fatal(err)
	}
}
