package main

import (
	"crypto/ed25519"
	"crypto/sha256"
	_ "embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"time"
)

//go:embed VERSION
var buildVersion string

const releases = "https://github.com/muhammetc4nk-ux/profilkesimpro/releases/download/"
const updateFeed = releases + "windows-updates/ProfilX-Windows-update.json"
const releaseKey = "a59b99043cc2857f0d5f35fa2a4b4bd9f90e11af810d14f05e70c10d29b01e7a"
const maxManifestBytes = 16384
const maxEXEBytes = 30 << 20

type release struct {
	Code    int    `json:"versionCode"`
	Version string `json:"versionName"`
	Size    int64  `json:"exeBytes"`
	Hash    string `json:"sha256"`
}

type signedRelease struct {
	Data      []byte `json:"data"`
	Signature []byte `json:"signature"`
}

var releaseVersionPattern = regexp.MustCompile(`^[0-9]{1,5}\.[0-9]{1,5}\.[0-9]{1,5}$`)

func localVersion() int {
	code, _, _ := strings.Cut(strings.TrimSpace(buildVersion), " ")
	value, _ := strconv.Atoi(code)
	return value
}

func validateRelease(body []byte, key ed25519.PublicKey, installed int) (*release, error) {
	var signed signedRelease
	if err := json.Unmarshal(body, &signed); err != nil {
		return nil, err
	}
	if !ed25519.Verify(key, signed.Data, signed.Signature) {
		return nil, errors.New("invalid release signature")
	}
	var info release
	if err := json.Unmarshal(signed.Data, &info); err != nil {
		return nil, err
	}
	digest, err := hex.DecodeString(info.Hash)
	if !releaseVersionPattern.MatchString(info.Version) || info.Code <= 0 ||
		err != nil || len(digest) != sha256.Size || info.Size <= 0 || info.Size > maxEXEBytes {
		return nil, errors.New("invalid release metadata")
	}
	if info.Code <= installed {
		return nil, nil
	}
	return &info, nil
}

func checkDownloadURL(location *url.URL) error {
	if location.Scheme != "https" || location.User != nil ||
		(location.Port() != "" && location.Port() != "443") {
		return errors.New("invalid release source")
	}
	switch location.Hostname() {
	case "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com":
		return nil
	default:
		return errors.New("unknown release host")
	}
}

func fetchReleaseURL(address string, timeout time.Duration) (io.ReadCloser, error) {
	location, err := url.Parse(address)
	if err != nil {
		return nil, err
	}
	if err := checkDownloadURL(location); err != nil {
		return nil, err
	}
	client := &http.Client{
		Timeout: timeout,
		CheckRedirect: func(req *http.Request, via []*http.Request) error {
			if len(via) >= 5 {
				return errors.New("too many redirects")
			}
			return checkDownloadURL(req.URL)
		},
	}
	response, err := client.Get(address)
	if err != nil {
		return nil, err
	}
	if response.StatusCode != http.StatusOK {
		response.Body.Close()
		return nil, fmt.Errorf("release HTTP %d", response.StatusCode)
	}
	return response.Body, nil
}

func latestRelease() (*release, error) {
	input, err := fetchReleaseURL(updateFeed, 4*time.Second)
	if err != nil {
		return nil, err
	}
	defer input.Close()
	body, err := io.ReadAll(io.LimitReader(input, maxManifestBytes+1))
	if err != nil || len(body) > maxManifestBytes {
		return nil, errors.New("invalid release manifest size")
	}
	key, err := hex.DecodeString(releaseKey)
	if err != nil || len(key) != ed25519.PublicKeySize {
		return nil, errors.New("invalid public key")
	}
	return validateRelease(body, ed25519.PublicKey(key), localVersion())
}

func downloadRelease(info *release, folder string) (string, error) {
	input, err := fetchReleaseURL(releases+"windows-"+info.Version+"/ProfilX-Windows-x64.exe", 90*time.Second)
	if err != nil {
		return "", err
	}
	defer input.Close()
	updates := filepath.Join(folder, "updates")
	if err := os.MkdirAll(updates, 0700); err != nil {
		return "", err
	}
	output, err := os.CreateTemp(updates, "ProfilX-*.exe")
	if err != nil {
		return "", err
	}
	digest := sha256.New()
	size, copyErr := io.Copy(io.MultiWriter(output, digest), io.LimitReader(input, info.Size+1))
	closeErr := output.Close()
	if copyErr != nil || closeErr != nil || size != info.Size || !strings.EqualFold(hex.EncodeToString(digest.Sum(nil)), info.Hash) {
		os.Remove(output.Name())
		return "", errors.New("release verification failed")
	}
	return output.Name(), nil
}
